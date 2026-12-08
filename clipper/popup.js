// Zalmoxis Browser Clipper helper (#97)
export async function buildClipPayload(tab) {
  return {
    url: tab.url,
    title: tab.title || tab.url,
    clippedAt: new Date().toISOString(),
    target: "research_article"
  };
}
