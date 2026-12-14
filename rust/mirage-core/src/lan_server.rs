use std::io::{Read, Write};
use std::net::{TcpListener, TcpStream};
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::thread;
use std::time::Duration;

struct LanState {
    running: Arc<AtomicBool>,
    seq: Arc<AtomicU64>,
    latest_json: Arc<Mutex<String>>,
    port: Mutex<u16>,
}

static LAN_STATE: OnceLock<LanState> = OnceLock::new();

fn state() -> &'static LanState {
    LAN_STATE.get_or_init(|| LanState {
        running: Arc::new(AtomicBool::new(false)),
        seq: Arc::new(AtomicU64::new(0)),
        latest_json: Arc::new(Mutex::new(
            r#"{"status":"ready","message":"No scan yet"}"#.to_string(),
        )),
        port: Mutex::new(8765),
    })
}

/// Publishes the latest scan JSON to connected LAN HTTP & SSE clients.
pub fn publish_latest(json_str: &str) {
    let st = state();
    if let Ok(mut guard) = st.latest_json.lock() {
        *guard = json_str.to_string();
    }
    st.seq.fetch_add(1, Ordering::Release);
}

pub fn is_running() -> bool {
    state().running.load(Ordering::Acquire)
}

pub fn current_port() -> u16 {
    *state().port.lock().unwrap_or_else(|e| e.into_inner())
}

/// Starts a zero-dependency local HTTP + Server-Sent Events (SSE) JSON server on `0.0.0.0:<port>`.
/// Endpoints:
/// - `GET /latest` -> latest scan JSON (`application/json`)
/// - `GET /stream` -> live SSE JSON stream (`text/event-stream`)
/// - `GET /health` -> server status JSON
pub fn start_server(port: u16) -> Result<u16, String> {
    let st = state();
    if st.running.load(Ordering::Acquire) {
        return Ok(current_port());
    }

    let bind_port = if port == 0 { 8765 } else { port };
    let listener = TcpListener::bind(("0.0.0.0", bind_port))
        .map_err(|e| format!("bind 0.0.0.0:{bind_port} failed: {e}"))?;
    let actual_port = listener
        .local_addr()
        .map(|a| a.port())
        .unwrap_or(bind_port);

    listener
        .set_nonblocking(true)
        .map_err(|e| format!("set_nonblocking failed: {e}"))?;

    *st.port.lock().unwrap_or_else(|e| e.into_inner()) = actual_port;
    st.running.store(true, Ordering::Release);

    let running = Arc::clone(&st.running);
    let seq = Arc::clone(&st.seq);
    let latest_json = Arc::clone(&st.latest_json);

    thread::spawn(move || {
        while running.load(Ordering::Acquire) {
            match listener.accept() {
                Ok((stream, _addr)) => {
                    let r = Arc::clone(&running);
                    let s = Arc::clone(&seq);
                    let l = Arc::clone(&latest_json);
                    thread::spawn(move || handle_client(stream, r, s, l));
                }
                Err(ref e) if e.kind() == std::io::ErrorKind::WouldBlock => {
                    thread::sleep(Duration::from_millis(50));
                }
                Err(_) => {
                    thread::sleep(Duration::from_millis(100));
                }
            }
        }
    });

    Ok(actual_port)
}

pub fn stop_server() {
    state().running.store(false, Ordering::Release);
}

fn handle_client(
    mut stream: TcpStream,
    running: Arc<AtomicBool>,
    seq: Arc<AtomicU64>,
    latest_json: Arc<Mutex<String>>,
) {
    let _ = stream.set_read_timeout(Some(Duration::from_secs(2)));
    let _ = stream.set_write_timeout(Some(Duration::from_secs(5)));

    let mut req_buf = [0u8; 1024];
    let n = match stream.read(&mut req_buf) {
        Ok(n) if n > 0 => n,
        _ => return,
    };
    let req = String::from_utf8_lossy(&req_buf[..n]);
    let first_line = req.lines().next().unwrap_or("");
    let path = first_line.split_whitespace().nth(1).unwrap_or("/");

    match path {
        "/health" => {
            let body = r#"{"ok":true,"service":"padros-watcher","endpoints":["/latest","/stream","/health"]}"#;
            let _ = write_http_json(&mut stream, "200 OK", body);
        }
        "/stream" => {
            let header = "HTTP/1.1 200 OK\r\n\
                Content-Type: text/event-stream\r\n\
                Cache-Control: no-cache\r\n\
                Connection: keep-alive\r\n\
                Access-Control-Allow-Origin: *\r\n\r\n";
            if stream.write_all(header.as_bytes()).is_err() {
                return;
            }
            let _ = stream.flush();

            let mut last_sent = u64::MAX;
            while running.load(Ordering::Acquire) {
                let cur = seq.load(Ordering::Acquire);
                if cur != last_sent {
                    let payload = latest_json
                        .lock()
                        .map(|g| g.clone())
                        .unwrap_or_else(|_| "{}".to_string());
                    let compact = payload.replace('\n', " ");
                    let frame = format!("id: {cur}\ndata: {compact}\n\n");
                    if stream.write_all(frame.as_bytes()).is_err() || stream.flush().is_err() {
                        break;
                    }
                    last_sent = cur;
                }
                thread::sleep(Duration::from_millis(80));
            }
        }
        "/" | "/latest" => {
            let body = latest_json
                .lock()
                .map(|g| g.clone())
                .unwrap_or_else(|_| "{}".to_string());
            let _ = write_http_json(&mut stream, "200 OK", &body);
        }
        _ => {
            let _ = write_http_json(
                &mut stream,
                "404 Not Found",
                r#"{"error":"not found","endpoints":["/latest","/stream","/health"]}"#,
            );
        }
    }
}

fn write_http_json(stream: &mut TcpStream, status: &str, body: &str) -> std::io::Result<()> {
    let resp = format!(
        "HTTP/1.1 {status}\r\n\
         Content-Type: application/json; charset=utf-8\r\n\
         Content-Length: {}\r\n\
         Access-Control-Allow-Origin: *\r\n\
         Connection: close\r\n\r\n\
         {body}",
        body.len()
    );
    stream.write_all(resp.as_bytes())?;
    stream.flush()
}
