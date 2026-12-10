// Cloudflare Pages "advanced mode" worker for learnvault.pages.dev
// The website itself now lives INSIDE the Worker (worker_admin_v2.js), so this short address simply
// passes every request on to it: the page, /download, /admin, /privacy, /delete-account and the Saathi chat.
// The phone app is NOT touched: it keeps talking to the old Worker address.

const ORIGIN = "https://learnvault-proxy.skboy809226.workers.dev";

export default {
  async fetch(request) {
    const url = new URL(request.url);
    const target = new URL(url.pathname + url.search, ORIGIN);
    // method, body and headers (including the admin Authorization header) go through unchanged
    const res = await fetch(new Request(target, request));
    // GitHub download links are on another host, so redirects must reach the visitor as they are
    return new Response(res.body, res);
  },
};
