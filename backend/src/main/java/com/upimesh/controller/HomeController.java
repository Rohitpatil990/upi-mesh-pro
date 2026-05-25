package com.upimesh.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class HomeController {

    @GetMapping("/")
    @ResponseBody
    public String home() {
        return """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"><title>UPI Mesh Pro</title>
        <style>
          body{font-family:-apple-system,Segoe UI,sans-serif;background:#0b1020;color:#e6e8f0;
               max-width:900px;margin:60px auto;padding:0 24px;line-height:1.6}
          h1{font-size:34px;margin-bottom:8px;background:linear-gradient(90deg,#00d4ff,#7b61ff);
             -webkit-background-clip:text;background-clip:text;color:transparent}
          .sub{color:#8b93ad;margin-bottom:32px}
          .card{background:#141a36;border:1px solid #232a4d;border-radius:12px;
                padding:20px;margin-bottom:16px}
          a{color:#7ab8ff;text-decoration:none;font-weight:600}
          a:hover{text-decoration:underline}
          code{background:#1d2547;padding:2px 8px;border-radius:4px;color:#ffb86c}
          .tag{display:inline-block;padding:3px 10px;border-radius:999px;
               background:#1d2547;color:#7ab8ff;font-size:12px;margin-right:6px}
        </style></head><body>
          <h1>🛰️  UPI Mesh Pro</h1>
          <div class="sub">Offline-first, mesh-routed, end-to-end-encrypted UPI payment infrastructure</div>

          <div class="card">
            <div><span class="tag">v1.0.0</span><span class="tag">Java 17</span><span class="tag">Spring Boot 3</span><span class="tag">WebSocket</span><span class="tag">JWT</span></div>
            <p>This is the backend API. The React dashboard lives in <code>/frontend</code>.</p>
          </div>

          <div class="card">
            <h3>Live Endpoints</h3>
            <p>📚  <a href="/swagger-ui.html">Swagger UI</a> — interactive API explorer</p>
            <p>❤️  <a href="/actuator/health">Health</a> &nbsp;·&nbsp;
               📊 <a href="/actuator/prometheus">Prometheus metrics</a></p>
            <p>🗄️  <a href="/h2-console">H2 Console</a> — JDBC URL <code>jdbc:h2:mem:upimesh</code></p>
            <p>🔌 WebSocket: <code>ws://localhost:8080/ws/events</code></p>
          </div>

          <div class="card">
            <h3>Quick smoke test</h3>
            <pre style="background:#0a0f24;padding:12px;border-radius:8px;overflow:auto">
# 1. Inject a payment
curl -X POST http://localhost:8080/api/v1/demo/send \\
  -H 'Content-Type: application/json' \\
  -d '{"senderVpa":"alice@upimesh","receiverVpa":"bob@upimesh","amount":500,"pin":"1234","ttl":6,"senderDeviceId":"phone-alice"}'

# 2. Run gossip
curl -X POST http://localhost:8080/api/v1/mesh/gossip

# 3. Flush bridges to backend
curl -X POST http://localhost:8080/api/v1/mesh/flush

# 4. View accounts
curl http://localhost:8080/api/v1/dashboard/accounts</pre>
          </div>
        </body></html>
        """;
    }
}
