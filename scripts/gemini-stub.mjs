// Local stand-in for the Gemini API, for developing and debugging the Pulsy chat (dev only).
// The backend calls POST {GEMINI_BASE_URL}/v1beta/models/{model}:generateContent; this server answers
// with a canned reply chosen by a keyword in the member's message, so every chat variant can be
// produced on demand without a real key.
//
// Run:   node scripts/gemini-stub.mjs            (port 8790, or GEMINI_STUB_PORT)
// Then start the backend with GEMINI_BASE_URL=http://localhost:8790 and GEMINI_API_KEY=dummy.
//
// Keywords (anywhere in the chat message):
//   #proposal  LOG_PROPOSAL with steps, sleep and water (no workouts)
//   #workout   LOG_PROPOSAL with one workout only
//   #reject    a proposal out of range: the app answers TEXT "could not log that"
//   #badjson   a reply that is not JSON: fallback
//   #fenced    the reply wrapped in a ```json fence (accepted)
//   #blocked   no candidates, a safety block reason: fallback
//   #error     HTTP 500: fallback
//   #slow      a normal reply after 30 s (past the backend timeout): fallback
//   anything else: a plain TEXT reply
import http from 'node:http';

const PORT = Number(process.env.GEMINI_STUB_PORT ?? 8790);

const reply = (text) => ({
  candidates: [{ content: { role: 'model', parts: [{ text }] }, finishReason: 'STOP' }],
  usageMetadata: { promptTokenCount: 120, candidatesTokenCount: 40, totalTokenCount: 160 },
});
const json = (value) => JSON.stringify(value);

/** The text of the member's last turn in the generateContent body. */
const lastMessage = (body) => {
  const contents = Array.isArray(body?.contents) ? body.contents : [];
  const last = contents.filter((c) => c.role === 'user').at(-1);
  return (last?.parts ?? []).map((p) => p.text ?? '').join(' ');
};

const answer = (message) => {
  if (message.includes('#error')) return { status: 500, body: { error: { code: 500, message: 'stub: internal error' } } };
  if (message.includes('#blocked')) return { status: 200, body: { promptFeedback: { blockReason: 'SAFETY' } } };
  if (message.includes('#badjson')) return { status: 200, body: reply('Sure! I logged that for you.') };
  if (message.includes('#proposal')) {
    return { status: 200, body: reply(json({ type: 'LOG_PROPOSAL', reply: 'Shall I log 8,000 steps, 7 hours of sleep and 6 glasses of water for today?',
      proposal: { steps: 8000, sleepMinutes: 420, waterGlasses: 6 } })) };
  }
  if (message.includes('#workout')) {
    return { status: 200, body: reply(json({ type: 'LOG_PROPOSAL', reply: 'Shall I log a 30 minute run?',
      proposal: { workouts: [{ workoutTypeId: 3, minutes: 30 }] } })) };
  }
  if (message.includes('#reject')) {
    return { status: 200, body: reply(json({ type: 'LOG_PROPOSAL', reply: 'Logging that now.', proposal: { steps: 999999 } })) };
  }
  if (message.includes('#fenced')) {
    return { status: 200, body: reply('```json\n' + json({ type: 'TEXT', reply: 'Fenced reply, still fine.' }) + '\n```') };
  }
  return { status: 200, body: reply(json({ type: 'TEXT', reply: 'Great effort today! Keep moving and drink some water.' })) };
};

const server = http.createServer((req, res) => {
  let raw = '';
  req.on('data', (chunk) => (raw += chunk));
  req.on('end', () => {
    if (req.method !== 'POST' || !/:generateContent$/.test(req.url.split('?')[0])) {
      res.writeHead(404, { 'content-type': 'application/json' }).end(json({ error: { code: 404, message: 'stub: unknown path' } }));
      return;
    }
    let body = {};
    try {
      body = JSON.parse(raw || '{}');
    } catch {
      // answer anyway
    }
    const message = lastMessage(body);
    const { status, body: out } = answer(message);
    const send = () => res.writeHead(status, { 'content-type': 'application/json' }).end(json(out));
    console.log(`${new Date().toISOString()} ${status} "${message.slice(0, 60)}"`);
    if (message.includes('#slow')) setTimeout(send, 30_000);
    else send();
  });
});

server.listen(PORT, '127.0.0.1', () => console.log(`Gemini stub on http://localhost:${PORT} (GEMINI_BASE_URL)`));
