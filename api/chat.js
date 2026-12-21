// Vercel serverless endpoint. Keep GEMINI_API_KEY in Vercel Environment Variables.
export default async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return res.status(405).json({ error: "Method not allowed." });
  }

  const key = process.env.GEMINI_API_KEY;
  if (!key) {
    return res.status(503).json({ error: "AI is not configured yet. Add GEMINI_API_KEY in the hosting environment." });
  }

  let body = req.body || {};
  if (typeof body === "string") {
    try { body = JSON.parse(body); } catch { body = {}; }
  }
  const message = typeof body.message === "string" ? body.message.trim() : "";
  const history = Array.isArray(body.history) ? body.history.slice(-12) : [];
  if (!message) return res.status(400).json({ error: "Please enter a message." });
  if (message.length > 4000) return res.status(400).json({ error: "Message is too long (maximum 4,000 characters)." });

  const contents = [];
  for (const item of history) {
    if (!item || !["user", "model"].includes(item.role) || typeof item.text !== "string") continue;
    contents.push({ role: item.role, parts: [{ text: item.text.slice(0, 4000) }] });
  }
  contents.push({ role: "user", parts: [{ text: message }] });

  try {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 35000);
    let upstream;
    try {
      upstream = await fetch(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
        {
          method: "POST",
          signal: controller.signal,
        headers: { "Content-Type": "application/json", "x-goog-api-key": key },
        body: JSON.stringify({
          systemInstruction: {
            parts: [{ text: "You are WAHI AI Personal Agent, a helpful, honest, concise personal assistant. Reply in the same language as the user (Urdu script for Urdu, English for English). Never claim to have performed actions you did not perform. Give clear practical steps." }]
          },
          contents,
          generationConfig: { temperature: 0.7, maxOutputTokens: 1200 }
        })
        }
      );
    } finally {
      clearTimeout(timeout);
    }

    const data = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      const providerMessage = data?.error?.message || "The AI provider returned an error.";
      const status = upstream.status === 429 ? 429 : upstream.status === 403 ? 403 : 502;
      return res.status(status).json({ error: providerMessage });
    }
    const answer = data?.candidates?.[0]?.content?.parts
      ?.map(part => part.text || "")
      .join("")
      .trim();
    if (!answer) return res.status(502).json({ error: "The AI provider returned an empty response. Please try again." });
    return res.status(200).json({ reply: answer });
  } catch {
    return res.status(502).json({ error: "Could not reach the AI service. Please try again." });
  }
}
