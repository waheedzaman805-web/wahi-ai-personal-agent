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

  const isJobSearch = /\\b(job|jobs|vacancy|vacancies|career|hiring)\\b|نوکری|جاب|ملازمت|روزگار/i.test(message);\n\n  const requestBody = {\n    systemInstruction: {
      parts: [{ text: "You are WAHI AI Personal Agent, a helpful, honest, action-oriented assistant. Reply in the same language as the user (Urdu script for Urdu, English for English). WAHI AI is an assistant project configured by its user and powered by a Google Gemini model; do not say Google created this particular assistant or that the user trained the underlying AI model. Never claim to have performed actions you did not perform, accessed the phone, searched live jobs, sent messages, or made calls unless a connected tool actually did so. For job-search requests, use the provided live Google Search results, focus on current Pakistan opportunities (especially remote and KPK/Bannu if relevant), include employer, role, location, salary if published, requirements, date and application link where available, and clearly say when details cannot be verified. Do not invent vacancies. Keep answers concise and actionable." }]
    },
    contents,
    generationConfig: { temperature: 0.4, maxOutputTokens: 1600 }
  };

  // Keep the total wait bounded: one fast primary model and one fallback only.
  const models = ["gemini-3.8-flash", "gemini-3.5-flash-lite"];
  let lastStatus = 502;
  let lastMessage = "The AI provider returned an error.";

  for (const model of models) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 10000);
    let upstream;
    try {
      const endpoint = isJobSearch
        ? "https://generativelanguage.googleapis.com/v1beta/interactions"
        : `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;
      const payload = isJobSearch
        ? {
            model,
            input: [
              "You are WAHI AI Personal Agent. Search the live web for current job vacancies in Pakistan. Prioritize remote work, Khyber Pakhtunkhwa and Bannu. Include employer, job title, city/remote status, published salary if available, requirements, posting date and direct application URL. Do not invent listings. Reply in the user\u0027s language.",
              ...contents.map(item => (item.role === "user" ? "User: " : "Assistant: ") + item.parts.map(part => part.text).join("\n"))
            ].join("\n\n"),
            tools: [{ type: "google_search" }]
          }
        : requestBody;
      upstream = await fetch(endpoint, {
        method: "POST",
        signal: controller.signal,
        headers: { "Content-Type": "application/json", "x-goog-api-key": key },
        body: JSON.stringify(payload)
      });
    } catch (error) {
      clearTimeout(timeout);
      lastStatus = 502;
      lastMessage = error?.name === "AbortError" ? "The AI service timed out. Please try again." : "Could not reach the AI service. Please try again.";
      continue;
    } finally {
      clearTimeout(timeout);
    }

    const data = await upstream.json().catch(() => ({}));
    if (upstream.ok) {
      const answer = isJobSearch
        ? (data?.output_text || data?.steps?.filter(step => step.type === "model_output")
            ?.flatMap(step => step.content || [])
            ?.map(block => block.text || "")
            ?.join("\n") || "").trim()
        : (data?.candidates?.[0]?.content?.parts?.map(part => part.text || "").join("").trim() || "");
      if (answer) return res.status(200).json({ reply: answer });
      lastStatus = 502;
      lastMessage = "The AI provider returned an empty response. Please try again.";
      continue;
    }

    lastStatus = upstream.status === 429 ? 429 : upstream.status === 403 ? 403 : 502;
    lastMessage = data?.error?.message || "The AI provider returned an error.";

    // Only switch models for temporary capacity/availability errors.
    if (![429, 500, 502, 503, 504].includes(upstream.status)) {
      return res.status(lastStatus).json({ error: lastMessage });
    }
  }

  return res.status(lastStatus).json({ error: lastMessage });
}
