#include <jni.h>
#include "llama.h"
#include <algorithm>
#include <atomic>
#include <mutex>
#include <memory>
#include <string>
#include <vector>
#include <stdexcept>
#include <cstdint>

namespace {
struct State {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    llama_sampler * sampler = nullptr;
    int remaining = 0;
    std::atomic<bool> cancelled{false};
    ~State() {
        if (sampler) llama_sampler_free(sampler);
        if (ctx) llama_free(ctx);
        if (model) llama_model_free(model);
    }
};
std::once_flag init;
void fail(JNIEnv * env, const char * msg) {
    env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), msg);
}
State & state(jlong h) {
    if (!h) throw std::runtime_error("No native model loaded");
    return *reinterpret_cast<State *>(static_cast<intptr_t>(h));
}
std::string bytes(JNIEnv * env, jbyteArray input) {
    if (!input) throw std::runtime_error("Missing input");
    auto n = env->GetArrayLength(input);
    if (n > 65536) throw std::runtime_error("Input exceeds native byte limit");
    std::string s(n, '\0');
    env->GetByteArrayRegion(input, 0, n, reinterpret_cast<jbyte *>(s.data()));
    if (env->ExceptionCheck()) throw std::runtime_error("Cannot read input");
    return s;
}
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_zalmoxis_app_NativeGguf_probe(JNIEnv * env, jobject) {
    try {
        std::call_once(init, [] { llama_backend_init(); });
        return env->NewStringUTF("llama.cpp/arm64-cpu-initialized");
    } catch (...) {
        return nullptr;
    }
}
extern "C" JNIEXPORT void JNICALL
Java_com_zalmoxis_app_NativeGguf_cancel(JNIEnv *, jobject, jlong h) {
    if (!h) return;
    reinterpret_cast<State *>(static_cast<intptr_t>(h))->cancelled.store(true, std::memory_order_relaxed);
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_zalmoxis_app_NativeGguf_open(JNIEnv * env, jobject, jbyteArray path, jint threads, jint context) {
    try {
        std::call_once(init, [] { llama_backend_init(); });
        auto p = bytes(env, path);
        if (p.find('\0') != std::string::npos) throw std::runtime_error("Invalid model path");
        auto s = std::make_unique<State>();
        auto mp = llama_model_default_params();
        mp.n_gpu_layers = 0;
        mp.use_mmap = true;
        s->model = llama_model_load_from_file(p.c_str(), mp);
        if (!s->model) throw std::runtime_error("GGUF model could not be loaded");
        auto cp = llama_context_default_params();
        cp.n_ctx = std::clamp<int>(context, 512, 2048);
        cp.n_batch = 128;
        cp.n_ubatch = 128;
        cp.n_threads = cp.n_threads_batch = std::clamp<int>(threads, 1, 4);
        s->ctx = llama_init_from_model(s->model, cp);
        if (!s->ctx) throw std::runtime_error("GGUF context allocation failed");
        return reinterpret_cast<intptr_t>(s.release());
    } catch (const std::exception & e) { fail(env, e.what()); return 0; }
}
extern "C" JNIEXPORT void JNICALL
Java_com_zalmoxis_app_NativeGguf_begin(JNIEnv * env, jobject, jlong h, jbyteArray input, jint limit) {
    try {
        auto & s = state(h);
        s.cancelled.store(false, std::memory_order_relaxed);
        auto prompt = bytes(env, input);
        if (prompt.find('\0') != std::string::npos) throw std::runtime_error("Invalid prompt");
        const auto * vocab = llama_model_get_vocab(s.model);
        const char * tmpl = llama_model_chat_template(s.model, nullptr);
        if (!tmpl) throw std::runtime_error("Model lacks a supported chat template");
        llama_chat_message msgs[] = {{"system", "You are Zalmoxis, an offline assistant. You cannot execute tools."}, {"user", prompt.c_str()}};
        int needed = llama_chat_apply_template(tmpl, msgs, 2, true, nullptr, 0);
        if (needed <= 0 || needed > 131072) throw std::runtime_error("Unsupported chat template");
        std::vector<char> rendered(needed + 1);
        int n = llama_chat_apply_template(tmpl, msgs, 2, true, rendered.data(), rendered.size());
        if (n <= 0 || n > needed) throw std::runtime_error("Chat template failed");
        int count = llama_tokenize(vocab, rendered.data(), n, nullptr, 0, true, true);
        if (count >= 0 || count == INT32_MIN) throw std::runtime_error("Tokenization failed");
        count = -count;
        s.remaining = std::clamp<int>(limit, 1, 512);
        if (count + s.remaining > static_cast<int>(llama_n_ctx(s.ctx))) throw std::runtime_error("Prompt exceeds context budget");
        std::vector<llama_token> tokens(count);
        if (llama_tokenize(vocab, rendered.data(), n, tokens.data(), count, true, true) != count) throw std::runtime_error("Tokenization failed");
        llama_memory_clear(llama_get_memory(s.ctx), true);
        if (s.sampler) { llama_sampler_free(s.sampler); s.sampler = nullptr; }
        s.sampler = llama_sampler_init_greedy();
        if (!s.sampler) throw std::runtime_error("Sampler allocation failed");
        for (int i = 0; i < count; i += 128) {
            if (s.cancelled.load(std::memory_order_relaxed)) throw std::runtime_error("Inference cancelled");
            if (llama_decode(s.ctx, llama_batch_get_one(tokens.data() + i, std::min(128, count-i))) != 0)
                throw std::runtime_error("Prompt evaluation failed");
        }
    } catch (const std::exception & e) { fail(env, e.what()); }
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_zalmoxis_app_NativeGguf_next(JNIEnv * env, jobject, jlong h) {
    try {
        auto & s = state(h);
        if (!s.sampler || s.remaining <= 0 || s.cancelled.load(std::memory_order_relaxed)) {
            s.remaining = 0;
            return nullptr;
        }
        auto token = llama_sampler_sample(s.sampler, s.ctx, -1);
        const auto * vocab = llama_model_get_vocab(s.model);
        if (llama_vocab_is_eog(vocab, token)) { s.remaining = 0; return nullptr; }
        std::vector<char> piece(256);
        int n = llama_token_to_piece(vocab, token, piece.data(), piece.size(), 0, false);
        if (n < 0 && n >= -65536) {
            piece.resize(-n);
            n = llama_token_to_piece(vocab, token, piece.data(), piece.size(), 0, false);
        }
        if (n < 0 || n > static_cast<int>(piece.size())) throw std::runtime_error("Token conversion failed");
        --s.remaining;
        if (s.remaining > 0 && !s.cancelled.load(std::memory_order_relaxed)) {
            if (llama_decode(s.ctx, llama_batch_get_one(&token, 1)) != 0) throw std::runtime_error("Token evaluation failed");
        }
        auto out = env->NewByteArray(n);
        if (out && n) env->SetByteArrayRegion(out, 0, n, reinterpret_cast<const jbyte *>(piece.data()));
        return out;
    } catch (const std::exception & e) { fail(env, e.what()); return nullptr; }
}
extern "C" JNIEXPORT void JNICALL
Java_com_zalmoxis_app_NativeGguf_release(JNIEnv *, jobject, jlong h) {
    delete reinterpret_cast<State *>(static_cast<intptr_t>(h));
}
