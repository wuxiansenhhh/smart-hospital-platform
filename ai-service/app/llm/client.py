"""
统一 LLM 客户端（OpenAI 兼容接口）
- 配置全部来自环境变量/.env，不硬编码
- 支持 DeepSeek / 通义 / 智谱 / 任何 OpenAI 兼容服务
- Token 使用统计（内存计数，落库后续接）
- 超时、有限重试、调用次数限制
"""
import os
import json
import time
import threading
import urllib.request
import urllib.error

# ---------- 读取 .env ----------
def _load_env():
    env = {}
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".env")
    if os.path.exists(p):
        with open(p, encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if line and not line.startswith("#") and "=" in line:
                    k, v = line.split("=", 1)
                    env[k.strip()] = v.strip()
    return env

_env = _load_env()

def _get(key, default=""):
    return os.getenv(key, _env.get(key, default))

# ---------- 配置（可切换） ----------
API_KEY = _get("DEEPSEEK_API_KEY", "")
BASE_URL = _get("LLM_BASE_URL", "https://api.deepseek.com")
MODEL = _get("LLM_MODEL", "deepseek-chat")
TIMEOUT = int(_get("LLM_TIMEOUT", "30"))
MAX_RETRIES = int(_get("LLM_MAX_RETRIES", "2"))

# ---------- 调用统计（线程安全） ----------
_stats_lock = threading.Lock()
_stats = {
    "total_calls": 0,
    "success_calls": 0,
    "fail_calls": 0,
    "total_prompt_tokens": 0,
    "total_completion_tokens": 0,
    "total_latency_ms": 0,
}

def get_stats() -> dict:
    with _stats_lock:
        return dict(_stats)

def reset_stats():
    with _stats_lock:
        for k in _stats:
            _stats[k] = 0 if isinstance(_stats[k], int) else _stats[k]

def is_configured() -> bool:
    return bool(API_KEY)


def chat(system_prompt: str, user_prompt: str, temperature: float = 0.3, max_tokens: int = 800) -> dict:
    """
    统一聊天接口。返回:
      {"ok": bool, "content": str, "prompt_tokens": int, "completion_tokens": int, "latency_ms": int, "error": str}
    无 API Key 时返回 ok=False，由调用方降级。
    """
    if not API_KEY:
        return {"ok": False, "content": "", "prompt_tokens": 0, "completion_tokens": 0, "latency_ms": 0, "error": "NO_API_KEY"}

    url = BASE_URL.rstrip("/") + "/v1/chat/completions"
    body = json.dumps({
        "model": MODEL,
        "messages": [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": user_prompt},
        ],
        "temperature": temperature,
        "max_tokens": max_tokens,
    }).encode("utf-8")

    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {API_KEY}",
    }

    last_err = ""
    for attempt in range(MAX_RETRIES + 1):
        t0 = time.time()
        try:
            req = urllib.request.Request(url, data=body, headers=headers)
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            latency = int((time.time() - t0) * 1000)
            content = data["choices"][0]["message"]["content"].strip()
            usage = data.get("usage", {})
            pt = usage.get("prompt_tokens", 0)
            ct = usage.get("completion_tokens", 0)
            with _stats_lock:
                _stats["total_calls"] += 1
                _stats["success_calls"] += 1
                _stats["total_prompt_tokens"] += pt
                _stats["total_completion_tokens"] += ct
                _stats["total_latency_ms"] += latency
            return {"ok": True, "content": content, "prompt_tokens": pt, "completion_tokens": ct, "latency_ms": latency, "error": ""}
        except urllib.error.HTTPError as e:
            err_body = ""
            try:
                err_body = e.read().decode("utf-8")[:200]
            except Exception:
                pass
            last_err = f"HTTP {e.code}: {err_body}"
            # 4xx（鉴权/参数错）不重试
            if 400 <= e.code < 500:
                break
        except Exception as e:
            last_err = str(e)[:200]
        time.sleep(1.5 * (attempt + 1))

    with _stats_lock:
        _stats["total_calls"] += 1
        _stats["fail_calls"] += 1
    return {"ok": False, "content": "", "prompt_tokens": 0, "completion_tokens": 0, "latency_ms": int((time.time() - t0) * 1000), "error": last_err}
