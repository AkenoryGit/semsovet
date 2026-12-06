# Проверка сторожа сервера (watch.py) на поддельном сервере: python3 -I deploy/test_watch.py
import os
import shutil
import sys
import tempfile
import unittest
from collections import namedtuple

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import watch  # noqa: E402

Usage = namedtuple("Usage", "total used free")
GB = 1024 ** 3
MINUTE = 60


class FakeSystem:
    """Сервер с 2 ГБ памяти, подкачкой 1 ГБ и диском 20 ГБ; письма складываются в mails."""

    def __init__(self):
        self.t = 1_800_000_000.0
        self.avail_mb = 900
        self.swap_used_mb = 100
        self.disk_used_gb = 8
        self.kernel = []  # (время, строка)
        self.units = {"planovo": 0, "trener": 0, "semsovet": 0}
        self.down = set()
        self.mails = []
        self.mail_works = True

    def now(self):
        return self.t

    def meminfo(self):
        return {"MemTotal": 2048 * 1024, "MemAvailable": self.avail_mb * 1024,
                "SwapTotal": 1024 * 1024, "SwapFree": (1024 - self.swap_used_mb) * 1024}

    def disk(self):
        return Usage(20 * GB, self.disk_used_gb * GB, (20 - self.disk_used_gb) * GB)

    def kernel_lines(self, since, until):
        return [line for t, line in self.kernel if since < t <= until]

    def unit(self, name):
        return (name in self.units), self.units.get(name, 0)

    def health(self, port):
        name = next(n for n, _, p in watch.SERVICES if p == port)
        return name not in self.down

    def top(self):
        return ["300 МБ — java (trener)"]

    def send(self, subject, body):
        if self.mail_works:
            self.mails.append((subject, body))
        return self.mail_works

    def database_sizes(self):
        return [["semsovet", str(12 * 1024 ** 2)], ["trener", str(40 * 1024 ** 2)]]

    def read(self, path):
        return "2026-12-06T03:51:02+05:00\tok\t06.12.2026: semsovet-….dump.age" if "semsovet" in path else ""

    def version(self, root):
        return "0.1.42" if "semsovet" in root else ""

    def tick(self, minutes=5):
        self.t += minutes * MINUTE


class WatchTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        self.store = watch.Store(self.dir)
        self.sys = FakeSystem()

    def tearDown(self):
        shutil.rmtree(self.dir)

    def run_checks(self, count, minutes=5):
        for _ in range(count):
            watch.check(self.sys, self.store)
            self.sys.tick(minutes)

    def subjects(self):
        return [s for s, _ in self.sys.mails]

    def test_quiet_server_sends_nothing(self):
        self.run_checks(12)
        self.assertEqual(self.subjects(), [])

    def test_low_memory_alert_after_ten_minutes_once_then_recovery(self):
        self.sys.avail_mb = 180
        self.run_checks(2)  # 0 и 5 минут — рано
        self.assertEqual(self.subjects(), [])
        self.run_checks(1)  # 10 минут
        self.assertEqual(self.subjects(), ["Сервер: свободно 180 МБ памяти уже 10 минут"])
        self.assertIn("300 МБ — java (trener)", self.sys.mails[0][1])
        self.run_checks(60)  # ещё 5 часов — не чаще раза в 6 часов
        self.assertEqual(len(self.sys.mails), 1)
        self.run_checks(13)  # после 6 часов — снова
        self.assertEqual(len(self.sys.mails), 2)
        self.assertTrue(self.subjects()[1].startswith("Сервер: свободно 180 МБ памяти уже "))
        self.sys.avail_mb = 700
        self.run_checks(2)
        self.assertEqual(self.subjects()[2], "Сервер: снова в порядке — памяти хватает")
        self.assertIn("Тревога была с ", self.sys.mails[2][1])
        self.assertEqual(len(self.sys.mails), 3)

    def test_short_dip_is_not_an_alert(self):
        self.sys.avail_mb = 200
        self.run_checks(2)
        self.sys.avail_mb = 800
        self.run_checks(1)
        self.sys.avail_mb = 200
        self.run_checks(2)
        self.assertEqual(self.subjects(), [])

    def test_swap_and_disk(self):
        self.sys.swap_used_mb = 650
        self.sys.disk_used_gb = 17
        self.run_checks(1)
        self.assertEqual(sorted(self.subjects()), [
            "Сервер: диск занят на 85 %, свободно 3,0 ГБ",
            "Сервер: подкачка занята на 63 % (650 из 1024 МБ)",
        ])

    def test_oom_kill_alert_and_recovery_after_an_hour(self):
        self.run_checks(1)
        self.sys.kernel.append((self.sys.t - 30, "Memory cgroup out of memory: Killed process 4242 (java)"))
        self.sys.kernel.append((self.sys.t - 20, "usb 1-1: new device"))
        self.run_checks(1)
        self.assertEqual(self.subjects(), ["Сервер: ядро убило процесс из-за нехватки памяти (за последний час — 1)"])
        self.run_checks(11)  # меньше часа — тревога держится, писем больше нет
        self.assertEqual(len(self.sys.mails), 1)
        self.run_checks(2)
        self.assertEqual(self.subjects()[1], "Сервер: снова в порядке — убийств из-за памяти больше нет")

    def test_restarts_more_than_three_per_hour(self):
        self.run_checks(1)
        for _ in range(3):
            self.sys.units["trener"] += 1
            self.run_checks(1)
        self.assertEqual(self.subjects(), [])
        self.sys.units["trener"] += 1
        self.run_checks(1)
        self.assertEqual(self.subjects(), ["Сервер: Персоналка перезапускался 4 раз за час"])

    def test_manual_restart_resets_counter_without_false_alarm(self):
        self.sys.units["semsovet"] = 7
        self.run_checks(1)  # первый замер — точка отсчёта
        self.sys.units["semsovet"] = 0  # выкладка перезапустила службу руками
        self.run_checks(3)
        self.assertEqual(self.subjects(), [])

    def test_health_two_failures_in_a_row(self):
        self.sys.down.add("semsovet")
        self.run_checks(1)
        self.assertEqual(self.subjects(), [])
        self.run_checks(1)
        self.assertEqual(self.subjects(), ["Сервер: Семсовет не отвечает уже 10 минут"])
        self.sys.down.clear()
        self.run_checks(1)
        self.assertEqual(self.subjects()[1], "Сервер: снова в порядке — Семсовет отвечает")

    def test_missing_service_is_skipped(self):
        del self.sys.units["planovo"]
        self.sys.down.add("planovo")
        self.run_checks(3)
        self.assertEqual(self.subjects(), [])

    def test_failed_mail_is_retried_next_check(self):
        self.sys.disk_used_gb = 18
        self.sys.mail_works = False
        self.run_checks(1)
        self.sys.mail_works = True
        self.run_checks(1)
        self.assertEqual(len(self.sys.mails), 1)

    def test_weekly_summary_and_memory_trend(self):
        for avail in (700, 600, 500):
            self.sys.avail_mb = avail
            self.run_checks(7 * 24 * 12)
            self.sys.mails.clear()
            body = watch.weekly(self.sys, self.store)
        subject = self.subjects()[0]
        self.assertEqual(subject, "Сервер: сводка за неделю — свободной памяти не меньше 500 МБ")
        self.assertIn("Память: занято до 1548 из 2048 МБ, свободной не меньше 500 МБ.", body)
        self.assertIn("700 МБ → 600 МБ → 500 МБ", body)
        self.assertIn("пора присмотреться к тарифу выше", body)
        self.assertIn("Базы: semsovet — 12 МБ, trener — 40 МБ.", body)
        self.assertIn("Версии: Семсовет 0.1.42.", body)
        self.assertIn("Копия базы, Семсовет: ok", body)
        self.assertIn("Тревог за неделю не было.", body)
        # Замеры старше 8 дней не копятся: чистка раз в сутки, поэтому не больше 9 дней.
        self.assertLessEqual(len(self.store.samples()), 9 * 24 * 12)

    def test_weekly_lists_alerts(self):
        self.sys.disk_used_gb = 18
        self.run_checks(2)
        body = watch.weekly(self.sys, self.store)
        self.assertIn("Письма сторожа за неделю:", body)
        self.assertIn("Сейчас не в порядке: диск занят на 90 %", body)


if __name__ == "__main__":
    unittest.main()
