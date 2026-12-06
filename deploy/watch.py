#!/usr/bin/env python3
"""Сторож сервера (шаг 1.6а, architecture.md п. 6.1): /opt/semsovet/bin/watch.py, только стандартная библиотека Python.

    watch.py check   — раз в 5 минут (semsovet-watch.timer): замер, тревоги и «снова в порядке»
    watch.py weekly  — в воскресенье вечером (semsovet-watch-weekly.timer): сводка за неделю письмом

Смотрит весь сервер, а не только «Семсовет»: память общая на Планово, Персоналку и «Семсовет». Планово и
Персоналку только читает — ничего в них не меняет. Тревога, когда:
  - доступной памяти (MemAvailable) меньше 250 МБ дольше 10 минут;
  - подкачка занята больше чем наполовину;
  - диск занят больше чем на 80 %;
  - ядро убило процесс из-за нехватки памяти (за последний час);
  - служба planovo, trener или semsovet перезапускалась больше 3 раз за час;
  - /health службы не ответил две проверки подряд (10 минут).
Письмо по одной причине — не чаще раза в 6 часов; когда причина ушла — письмо «снова в порядке».
Письма — через planovo-alert (ящик Планово, адрес ALERT_EMAIL), не вышло — ящиком «Семсовета» (backup_mail.py).
Замеры для сводки — в SEMSOVET_WATCH_DIR (8 дней), в базу и в приложение они не идут.

Для проверки: SEMSOVET_WATCH_DIR, SEMSOVET_WATCH_NOW (время, секунды), SEMSOVET_WATCH_MAIL (команда письма),
SEMSOVET_WATCH_MEM_MB (порог памяти).
"""
import datetime
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
TZ_NAME = "Asia/Yekaterinburg"  # время в письмах — тюменское, как у копий базы

# Службы сервера: имя в systemd, как называем в письмах, порт /health на 127.0.0.1.
SERVICES = [("planovo", "Планово", 8080), ("trener", "Персоналка", 8090), ("semsovet", "Семсовет", 8100)]

MEM_MB = int(os.environ.get("SEMSOVET_WATCH_MEM_MB") or 250)
MEM_MINUTES = 10
SWAP_SHARE = 0.5
DISK_SHARE = 0.8
RESTARTS_PER_HOUR = 3
HEALTH_FAILS = 2
REPEAT_HOURS = 6
KEEP_DAYS = 8
OOM = re.compile(r"Out of memory|oom-kill|Killed process", re.IGNORECASE)


def mb(kb):
    return int(round(kb / 1024))


def gb(n_bytes):
    return f"{n_bytes / 1024 ** 3:.1f}".replace(".", ",")


def local(ts):
    """Время по Тюмени: «06.12 21:40» (часовой пояс — из системы, без сторонних библиотек)."""
    try:
        from zoneinfo import ZoneInfo
        moment = datetime.datetime.fromtimestamp(ts, ZoneInfo(TZ_NAME))
    except Exception:  # нет базы часовых поясов — время сервера
        moment = datetime.datetime.fromtimestamp(ts)
    return moment.strftime("%d.%m %H:%M")


class System:
    """Всё, что сторож читает с сервера и куда пишет письма; в тестах подменяется."""

    def now(self):
        return float(os.environ.get("SEMSOVET_WATCH_NOW") or time.time())

    def meminfo(self):
        values = {}
        with open("/proc/meminfo") as f:
            for line in f:
                name, rest = line.split(":", 1)
                values[name] = int(rest.split()[0])  # кБ
        return values

    def disk(self):
        return shutil.disk_usage("/")

    def kernel_lines(self, since, until):
        """Строки журнала ядра за промежуток; нет журнала — пусто."""
        try:
            out = subprocess.run(
                ["journalctl", "-k", "-q", "--no-pager", "-o", "cat", f"--since=@{int(since)}", f"--until=@{int(until)}"],
                capture_output=True, text=True, timeout=60)
            return out.stdout.splitlines()
        except (OSError, subprocess.SubprocessError):
            return []

    def unit(self, name):
        """(есть ли служба, число её автоматических перезапусков с последнего ручного запуска)."""
        try:
            out = subprocess.run(["systemctl", "show", "-p", "LoadState", "-p", "NRestarts", f"{name}.service"],
                                 capture_output=True, text=True, timeout=30).stdout
        except (OSError, subprocess.SubprocessError):
            return False, 0
        props = dict(line.split("=", 1) for line in out.splitlines() if "=" in line)
        return props.get("LoadState") == "loaded", int(props.get("NRestarts") or 0)

    def health(self, port):
        try:
            with urllib.request.urlopen(f"http://127.0.0.1:{port}/health", timeout=5) as r:
                return r.status == 200
        except Exception:
            return False

    def top(self):
        """Самые большие процессы по памяти — чтобы в письме было видно, кто съел память."""
        try:
            out = subprocess.run(["ps", "-eo", "rss=,user=,comm=", "--sort=-rss"], capture_output=True, text=True,
                                 timeout=30).stdout.splitlines()[:6]
        except (OSError, subprocess.SubprocessError):
            return []
        rows = []
        for line in out:
            parts = line.split(None, 2)
            if len(parts) == 3:
                rows.append(f"{mb(int(parts[0]))} МБ — {parts[2]} ({parts[1]})")
        return rows

    def send(self, subject, body):
        """True — письмо ушло. Сначала planovo-alert, потом ящик «Семсовета»."""
        commands = []
        custom = os.environ.get("SEMSOVET_WATCH_MAIL")
        if custom:
            commands.append([custom])
        else:
            if os.access("/usr/local/bin/planovo-alert", os.X_OK):
                commands.append(["/usr/local/bin/planovo-alert"])
            commands.append([sys.executable, "-I", os.path.join(HERE, "backup_mail.py"), "alert"])
        for command in commands:
            try:
                if subprocess.run(command + [subject, body], timeout=120).returncode == 0:
                    return True
            except (OSError, subprocess.SubprocessError):
                pass
        print(f"письмо не отправлено: {subject}", file=sys.stderr)
        return False

    def database_sizes(self):
        try:
            out = subprocess.run(["runuser", "-u", "postgres", "--", "psql", "-qtA", "-F", "|", "-c",
                                  "SELECT datname, pg_database_size(datname) FROM pg_database "
                                  "WHERE NOT datistemplate AND datname <> 'postgres' ORDER BY 1"],
                                 capture_output=True, text=True, timeout=60).stdout
        except (OSError, subprocess.SubprocessError):
            return []
        return [line.split("|") for line in out.splitlines() if "|" in line]

    def read(self, path):
        try:
            with open(path, encoding="utf-8") as f:
                return f.read().strip()
        except OSError:
            return ""

    def version(self, root):
        try:
            return "0.1." + os.path.basename(os.readlink(os.path.join(root, "current")))
        except OSError:
            return ""


class Store:
    """Состояние (state.json) и замеры (samples.jsonl, 8 дней) в папке сторожа."""

    def __init__(self, folder):
        self.folder = folder
        os.makedirs(folder, mode=0o755, exist_ok=True)

    def _path(self, name):
        return os.path.join(self.folder, name)

    def state(self):
        try:
            with open(self._path("state.json"), encoding="utf-8") as f:
                return json.load(f)
        except (OSError, ValueError):
            return {}

    def save_state(self, state):
        self._write("state.json", json.dumps(state, ensure_ascii=False, indent=1))

    def samples(self):
        rows = []
        try:
            with open(self._path("samples.jsonl"), encoding="utf-8") as f:
                for line in f:
                    try:
                        rows.append(json.loads(line))
                    except ValueError:
                        pass
        except OSError:
            pass
        return rows

    def add_sample(self, sample, prune_before=None):
        """Замер — строкой в конец файла; старые замеры вычищаются, когда задан prune_before (раз в сутки)."""
        if prune_before is None:
            with open(self._path("samples.jsonl"), "a", encoding="utf-8") as f:
                f.write(json.dumps(sample, ensure_ascii=False) + "\n")
            return
        keep = [s for s in self.samples() if s.get("t", 0) >= prune_before] + [sample]
        self._write("samples.jsonl", "".join(json.dumps(s, ensure_ascii=False) + "\n" for s in keep))

    def weeks(self):
        try:
            with open(self._path("weeks.json"), encoding="utf-8") as f:
                return json.load(f)
        except (OSError, ValueError):
            return []

    def save_weeks(self, weeks):
        self._write("weeks.json", json.dumps(weeks[-12:], ensure_ascii=False))

    def _write(self, name, text):
        tmp = self._path(name + ".new")
        with open(tmp, "w", encoding="utf-8") as f:
            f.write(text)
        os.replace(tmp, self._path(name))


def label_of(reason):
    """Короткое имя причины для письма «снова в порядке»."""
    kind, _, name = reason.partition(":")
    service = next((label for n, label, _ in SERVICES if n == name), name)
    return {
        "memory": "памяти хватает",
        "swap": "подкачка",
        "disk": "диск",
        "oom": "убийств из-за памяти больше нет",
        "restarts": f"{service} больше не перезапускается",
        "health": f"{service} отвечает",
    }.get(kind, reason)


def snapshot(sample, top):
    """Текст под тревогой и «снова в порядке»: что с сервером сейчас."""
    lines = [
        f"Память: доступно {sample['avail_mb']} из {sample['total_mb']} МБ.",
        f"Подкачка: занято {sample['swap_used_mb']} из {sample['swap_total_mb']} МБ.",
        f"Диск: занят на {round(sample['disk_share'] * 100)} %, свободно {gb(sample['disk_free'])} ГБ.",
    ]
    services = [f"{label} — {'отвечает' if sample['health'][name] else 'НЕ отвечает'}"
                for name, label, _ in SERVICES if name in sample["health"]]
    if services:
        lines.append("Службы: " + ", ".join(services) + ".")
    if top:
        lines.append("")
        lines.append("Больше всего памяти у процессов:")
        lines += ["  " + row for row in top]
    lines.append("")
    lines.append("Письмо от сторожа «Семсовета» (semsovet-watch), раз в 5 минут. Журнал: journalctl -u semsovet-watch -n 50.")
    return "\n".join(lines)


def check(system, store):
    now = system.now()
    state = store.state()
    last = state.get("last_check") or now - 300
    mem = system.meminfo()
    usage = system.disk()
    sample = {
        "t": now,
        "avail_mb": mb(mem.get("MemAvailable", 0)),
        "total_mb": mb(mem.get("MemTotal", 0)),
        "swap_total_mb": mb(mem.get("SwapTotal", 0)),
        "swap_used_mb": mb(mem.get("SwapTotal", 0) - mem.get("SwapFree", 0)),
        "disk_share": usage.used / usage.total if usage.total else 0,
        "disk_free": usage.free,
        "oom": sum(1 for line in system.kernel_lines(last, now) if OOM.search(line)),
        "restarts": {},
        "health": {},
    }

    problems = {}  # причина → текст тревоги

    # Память: ниже порога дольше 10 минут подряд.
    if sample["avail_mb"] < MEM_MB:
        low_since = state.get("low_since") or now
        state["low_since"] = low_since
        minutes = int((now - low_since) // 60)
        if minutes >= MEM_MINUTES:
            problems["memory"] = f"свободно {sample['avail_mb']} МБ памяти уже {minutes} минут"
    else:
        state.pop("low_since", None)

    if sample["swap_total_mb"] and sample["swap_used_mb"] > sample["swap_total_mb"] * SWAP_SHARE:
        share = round(sample["swap_used_mb"] * 100 / sample["swap_total_mb"])
        problems["swap"] = f"подкачка занята на {share} % ({sample['swap_used_mb']} из {sample['swap_total_mb']} МБ)"

    if sample["disk_share"] > DISK_SHARE:
        problems["disk"] = f"диск занят на {round(sample['disk_share'] * 100)} %, свободно {gb(sample['disk_free'])} ГБ"

    # Убийства из-за памяти — событие; тревога держится час после последнего.
    ooms = [t for t in state.get("oom_times", []) if t >= now - 3600] + [now] * sample["oom"]
    state["oom_times"] = ooms
    if ooms:
        problems["oom"] = f"ядро убило процесс из-за нехватки памяти (за последний час — {len(ooms)})"

    # Перезапуски: NRestarts растёт с каждым автоматическим перезапуском и сбрасывается ручным запуском.
    counters = state.setdefault("restart_count", {})
    history = state.setdefault("restart_times", {})
    health_fails = state.setdefault("health_fails", {})
    for name, label, port in SERVICES:
        loaded, count = system.unit(name)
        if not loaded:
            counters.pop(name, None)
            history.pop(name, None)
            health_fails.pop(name, None)
            continue
        previous = counters.get(name, count)
        delta = count - previous if count >= previous else count
        counters[name] = count
        sample["restarts"][name] = delta
        times = [t for t in history.get(name, []) if t >= now - 3600] + [now] * delta
        history[name] = times
        if len(times) > RESTARTS_PER_HOUR:
            problems[f"restarts:{name}"] = f"{label} перезапускался {len(times)} раз за час"
        ok = system.health(port)
        sample["health"][name] = ok
        health_fails[name] = 0 if ok else health_fails.get(name, 0) + 1
        if health_fails[name] >= HEALTH_FAILS:
            problems[f"health:{name}"] = f"{label} не отвечает уже {health_fails[name] * 5} минут"

    if now - state.get("pruned", 0) >= 86400:
        store.add_sample(sample, prune_before=now - KEEP_DAYS * 86400)
        state["pruned"] = now
    else:
        store.add_sample(sample)

    active = state.setdefault("alerts", {})
    log = [entry for entry in state.get("log", []) if entry[0] >= now - KEEP_DAYS * 86400]
    top = None
    for reason, text in problems.items():
        sent = active.get(reason, {}).get("sent")
        if sent is not None and now - sent < REPEAT_HOURS * 3600:
            continue
        top = system.top() if top is None else top
        subject = f"Сервер: {text}"
        if system.send(subject, f"{local(now)} — {text}.\n\n{snapshot(sample, top)}"):
            active[reason] = {"sent": now, "text": text, "since": active.get(reason, {}).get("since", now)}
            log.append([now, subject])
    for reason in [r for r in active if r not in problems]:
        text = active[reason]["text"]
        subject = f"Сервер: снова в порядке — {label_of(reason)}"
        top = system.top() if top is None else top
        body = f"{local(now)} — снова в порядке. Тревога была с {local(active[reason]['since'])}: {text}.\n\n{snapshot(sample, top)}"
        if system.send(subject, body):
            del active[reason]
            log.append([now, subject])
    state["log"] = log
    state["last_check"] = now
    store.save_state(state)
    return (f"память {sample['avail_mb']} МБ, подкачка {sample['swap_used_mb']} МБ, диск {round(sample['disk_share'] * 100)} %; "
            f"тревоги: {', '.join(sorted(active)) or 'нет'}")


def weekly(system, store):
    now = system.now()
    week = [s for s in store.samples() if s.get("t", 0) >= now - 7 * 86400]
    state = store.state()
    lines = [f"Сводка сервера за неделю по {local(now)[:5]} — от сторожа «Семсовета».", ""]
    if not week:
        lines.append("Замеров за неделю нет — сторож не работал?")
        min_avail = None
    else:
        min_avail = min(s["avail_mb"] for s in week)
        peak = max(s["total_mb"] - s["avail_mb"] for s in week)
        total = week[-1]["total_mb"]
        low = sum(1 for s in week if s["avail_mb"] < MEM_MB) * 5
        lines.append(f"Память: занято до {peak} из {total} МБ, свободной не меньше {min_avail} МБ"
                     + (f"; ниже {MEM_MB} МБ — около {low} минут." if low else "."))
        lines.append(f"Подкачка: занято до {max(s['swap_used_mb'] for s in week)} из {week[-1]['swap_total_mb']} МБ.")
        lines.append(f"Диск: занят на {round(week[-1]['disk_share'] * 100)} %, свободно {gb(week[-1]['disk_free'])} ГБ.")
        ooms = sum(s.get("oom", 0) for s in week)
        lines.append(f"Убийств из-за памяти: {ooms}." if ooms else "Убийств из-за памяти не было.")
        restarts = []
        for name, label, _ in SERVICES:
            if any(name in s.get("restarts", {}) for s in week):
                count = sum(s.get("restarts", {}).get(name, 0) for s in week)
                fails = sum(1 for s in week if s.get("health", {}).get(name) is False)
                restarts.append(f"{label} — перезапусков {count}, не отвечал {fails * 5} минут" if fails
                                else f"{label} — перезапусков {count}")
        if restarts:
            lines.append("Службы: " + "; ".join(restarts) + ".")
        lines.append(f"Замеров: {len(week)} (раз в 5 минут).")
    sizes = system.database_sizes()
    if sizes:
        lines.append("Базы: " + ", ".join(f"{name} — {round(int(size) / 1024 ** 2)} МБ" for name, size in sizes) + ".")
    versions = [f"{label} {v}" for label, v in (("Семсовет", system.version("/opt/semsovet")),
                                                  ("Персоналка", system.version("/opt/trener"))) if v]
    if versions:
        lines.append("Версии: " + ", ".join(versions) + ".")
    for label, path in (("Семсовет", "/var/lib/semsovet/backup-status"), ("Персоналка", "/var/lib/trener/backup-status")):
        status = system.read(path).split("\t")
        if len(status) >= 2:
            lines.append(f"Копия базы, {label}: {status[1]} — {status[2] if len(status) > 2 else ''} ({status[0][:16].replace('T', ' ')}).")

    weeks = store.weeks()
    if min_avail is not None:
        weeks.append({"t": now, "min_avail_mb": min_avail})
        store.save_weeks(weeks)
    recent = [w["min_avail_mb"] for w in weeks[-4:]]
    if len(recent) >= 2:
        lines.append("")
        lines.append("Свободная память в худший момент недели, по неделям: " + " → ".join(f"{v} МБ" for v in recent) + ".")
        if len(recent) >= 3 and all(a > b for a, b in zip(recent, recent[1:])):
            lines.append("Неделя за неделей свободной памяти всё меньше — пора присмотреться к тарифу выше.")

    alerts = [entry for entry in state.get("log", []) if entry[0] >= now - 7 * 86400]
    lines.append("")
    if alerts:
        lines.append("Письма сторожа за неделю:")
        lines += [f"  {local(t)} — {subject}" for t, subject in alerts]
    else:
        lines.append("Тревог за неделю не было.")
    if state.get("alerts"):
        lines.append("Сейчас не в порядке: " + "; ".join(a["text"] for a in state["alerts"].values()) + ".")
    subject = "Сервер: сводка за неделю" + (f" — свободной памяти не меньше {min_avail} МБ" if min_avail is not None else "")
    body = "\n".join(lines)
    if not system.send(subject, body):
        raise SystemExit(1)
    return body


def main(argv):
    store = Store(os.environ.get("SEMSOVET_WATCH_DIR", "/var/lib/semsovet/watch"))
    command = argv[1] if len(argv) > 1 else ""
    if command == "check":
        print(check(System(), store))
    elif command == "weekly":
        print(weekly(System(), store))
    else:
        raise SystemExit("watch.py check | weekly")


if __name__ == "__main__":
    main(sys.argv)
