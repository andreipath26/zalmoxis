/**
 * Pure, CSP-safe recursive-descent arithmetic evaluator for the Zalmoxis PWA.
 * Supports +, -, *, /, %, unary +/-, parentheses, and finite decimal numbers.
 * Never invokes eval() or Function().
 */

const MAX_EXPRESSION_LENGTH = 256;

function tokenize(expression) {
  if (typeof expression !== "string") {
    throw new TypeError("Expression must be a string.");
  }
  const trimmed = expression.trim();
  if (!trimmed) {
    throw new Error("Expression is empty.");
  }
  if (trimmed.length > MAX_EXPRESSION_LENGTH) {
    throw new Error("Expression exceeds maximum length.");
  }

  const tokens = [];
  let i = 0;
  while (i < trimmed.length) {
    const ch = trimmed[i];
    if (ch === " " || ch === "\t" || ch === "\n" || ch === "\r") {
      i += 1;
      continue;
    }
    if ((ch >= "0" && ch <= "9") || ch === ".") {
      let numStr = "";
      let seenDot = false;
      while (i < trimmed.length) {
        const c = trimmed[i];
        if (c >= "0" && c <= "9") {
          numStr += c;
          i += 1;
        } else if (c === "." && !seenDot) {
          seenDot = true;
          numStr += c;
          i += 1;
        } else {
          break;
        }
      }
      if (numStr === ".") {
        throw new Error("Invalid numeric literal '.'.");
      }
      const value = Number(numStr);
      if (!Number.isFinite(value)) {
        throw new Error("Numeric literal overflow.");
      }
      tokens.push({ type: "number", value });
      continue;
    }
    if (ch === "+" || ch === "-" || ch === "*" || ch === "/" || ch === "%") {
      tokens.push({ type: "op", value: ch });
      i += 1;
      continue;
    }
    if (ch === "(" || ch === ")") {
      tokens.push({ type: "paren", value: ch });
      i += 1;
      continue;
    }
    throw new Error(`Disallowed character in arithmetic expression: ${ch}`);
  }
  return tokens;
}

export function evalSafeArithmetic(expression) {
  const tokens = tokenize(expression);
  let pos = 0;

  function peek() {
    return pos < tokens.length ? tokens[pos] : null;
  }

  function consume() {
    const tok = tokens[pos];
    pos += 1;
    return tok;
  }

  function parseExpression() {
    let left = parseTerm();
    while (true) {
      const tok = peek();
      if (tok && tok.type === "op" && (tok.value === "+" || tok.value === "-")) {
        consume();
        const right = parseTerm();
        left = tok.value === "+" ? left + right : left - right;
        if (!Number.isFinite(left)) {
          throw new Error("Arithmetic result is not finite.");
        }
      } else {
        break;
      }
    }
    return left;
  }

  function parseTerm() {
    let left = parseUnary();
    while (true) {
      const tok = peek();
      if (
        tok &&
        tok.type === "op" &&
        (tok.value === "*" || tok.value === "/" || tok.value === "%")
      ) {
        consume();
        const right = parseUnary();
        if (tok.value === "*") {
          left = left * right;
        } else {
          if (right === 0) {
            throw new Error("Division by zero.");
          }
          left = tok.value === "/" ? left / right : left % right;
        }
        if (!Number.isFinite(left)) {
          throw new Error("Arithmetic result is not finite.");
        }
      } else {
        break;
      }
    }
    return left;
  }

  function parseUnary() {
    const tok = peek();
    if (tok && tok.type === "op" && (tok.value === "+" || tok.value === "-")) {
      consume();
      const operand = parseUnary();
      return tok.value === "-" ? -operand : operand;
    }
    return parsePrimary();
  }

  function parsePrimary() {
    const tok = peek();
    if (!tok) {
      throw new Error("Unexpected end of expression.");
    }
    if (tok.type === "number") {
      consume();
      return tok.value;
    }
    if (tok.type === "paren" && tok.value === "(") {
      consume();
      const inner = parseExpression();
      const close = peek();
      if (!close || close.type !== "paren" || close.value !== ")") {
        throw new Error("Mismatched opening parenthesis.");
      }
      consume();
      return inner;
    }
    throw new Error(`Unexpected token: ${tok.value}`);
  }

  const result = parseExpression();
  if (pos < tokens.length) {
    throw new Error(`Unexpected trailing token: ${tokens[pos].value}`);
  }
  return Object.is(result, -0) ? 0 : result;
}
