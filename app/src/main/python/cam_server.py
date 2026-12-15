import asyncio
import collections
import logging
import runpy
import signal
import sys
import threading
import time
import traceback

_log_buffer = collections.deque(maxlen=80)
_started = False
_lock = threading.Lock()


class _MemoryLogHandler(logging.Handler):
    def emit(self, record):
        try:
            msg = self.format(record)
            _log_buffer.append(msg)
        except Exception:
            pass


def _setup_logging():
    root = logging.getLogger()
    root.setLevel(logging.INFO)
    handler = _MemoryLogHandler()
    handler.setFormatter(logging.Formatter("%(asctime)s [%(levelname)s] %(name)s: %(message)s", "%H:%M:%S"))
    root.addHandler(handler)


def _patch_signals_for_worker_thread():
    orig_signal = signal.signal

    def safe_signal(sig, handler):
        if threading.current_thread() is threading.main_thread():
            return orig_signal(sig, handler)
        return None

    signal.signal = safe_signal

    orig_add_sig = getattr(asyncio.BaseEventLoop, "add_signal_handler", None)
    if orig_add_sig is not None:
        def safe_add_signal_handler(self, sig, callback, *args):
            if threading.current_thread() is threading.main_thread():
                return orig_add_sig(self, sig, callback, *args)
            return None

        asyncio.BaseEventLoop.add_signal_handler = safe_add_signal_handler


def _worker(camera_ip: str, username: str, password: str):
    _setup_logging()
    _patch_signals_for_worker_thread()

    while True:
        try:
            _log_buffer.append(f"Запуск aiopppp: IP={camera_ip}, user={username}")
            args = ["aiopppp", "-a", camera_ip, "-u", username]
            if password:
                args.extend(["-p", password])
            else:
                args.extend(["-p", ""])
            args.extend(["--log-level", "INFO"])
            sys.argv = args

            runpy.run_module("aiopppp", run_name="__main__")
        except SystemExit as exc:
            _log_buffer.append(f"aiopppp завершил работу (SystemExit: {exc})")
        except Exception:
            _log_buffer.append("Ошибка aiopppp:\n" + traceback.format_exc())

        time.sleep(3)


def start_server(camera_ip: str, username: str, password: str):
    global _started
    with _lock:
        if _started:
            return
        _started = True
        t = threading.Thread(
            target=_worker,
            args=(camera_ip, username, password),
            daemon=True,
            name="aiopppp-worker",
        )
        t.start()


def get_logs() -> str:
    if not _log_buffer:
        return "Логи пока пустые..."
    return "\n".join(_log_buffer)
