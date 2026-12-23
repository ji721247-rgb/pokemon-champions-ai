const express = require("express");
const http = require("http");
const WebSocket = require("ws");

const app = express();
const server = http.createServer(app);
const wss = new WebSocket.Server({ noServer: true });
app.use(express.static("public"));
app.get("/health", (_, res) => res.json({ ok: true }));

server.on("upgrade", (req, socket, head) => {
  if (req.url !== "/capture") return socket.destroy();
  wss.handleUpgrade(req, socket, head, ws => wss.emit("connection", ws, req));
});

const clients = new Set();
let busy = false;
let lastFrame = 0;

function broadcast(obj) {
  const text = JSON.stringify(obj);
  for (const client of clients) {
    if (client.readyState === WebSocket.OPEN) client.send(text);
  }
}

async function analyze(bytes) {
  const key = process.env.OPENAI_API_KEY;
  if (!key) return "서버 설정 오류: OPENAI_API_KEY가 없습니다.";
  const model = process.env.VISION_MODEL || "gpt-4.1-mini";
  const prompt = `포켓몬 챔피언스 싱글 배틀 코치입니다. 화면에 실제로 보이는 포켓몬, HP, 상태이상, 필드 효과, 기술만 읽으세요. 불확실한 정보는 추측하지 마세요. 한국어로 [상황] [추천 행동] [이유] [위험 요소] 순서로 간결히 답하세요. 게임에 없는 정보를 만들거나 승리를 보장하지 마세요.`;
  const response = await fetch("https://api.openai.com/v1/chat/completions", {
    method: "POST",
    headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      model, max_tokens: 350,
      messages: [{ role: "user", content: [
        { type: "text", text: prompt },
        { type: "image_url", image_url: {
          url: "data:image/jpeg;base64," + bytes.toString("base64"),
          detail: "low"
        }}
      ]}]
    })
  });
  if (!response.ok) throw new Error("Vision API " + response.status);
  const data = await response.json();
  return data.choices?.[0]?.message?.content || "분석 결과가 없습니다.";
}

wss.on("connection", ws => {
  clients.add(ws);
  ws.send(JSON.stringify({ type: "status", text: "서버 연결됨" }));
  ws.on("message", async (data, binary) => {
    if (!binary) return;
    const now = Date.now();
    if (busy || now - lastFrame < 3000) return;
    busy = true; lastFrame = now;
    try {
      broadcast({ type: "advice", text: await analyze(Buffer.from(data)) });
    } catch (e) {
      broadcast({ type: "error", text: "분석 실패: " + e.message });
    } finally { busy = false; }
  });
  ws.on("close", () => clients.delete(ws));
});

const port = Number(process.env.PORT || 3000);
server.listen(port, "0.0.0.0", () => console.log("Listening on " + port));
