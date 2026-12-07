"""Проверка TestFlight: почему Семсовет не ставится на iPhone. Только читает App Store Connect, ничего не меняет.

Показывает последние сборки (обработана ли, не истекла ли, состояние для внутренних и внешних тестировщиков),
группы TestFlight (внутренняя или внешняя, какие сборки в них, открытая ссылка), людей и приглашения в App Store
Connect, тестировщиков — и в конце подсказки, что поправить.

Репозиторий открытый, журнал сборки виден всем: имён и почт скрипт не печатает. Люди идут под номерами
(«пользователь 1», «тестировщик 2») с ролью и состоянием — автор узнаёт своих по ролям и группам. Названия групп
тоже не печатаются (в них бывают имена), кроме «Семьи» из architecture.md п. 8: остальные — «группа 2» и т. д.
Ссылка открытого тестирования не печатается: по ней мог бы записаться кто угодно.

Запуск: python3 testflight_status.py <путь к .p8>  (ASC_KEY_ID, ASC_ISSUER_ID — в окружении).
"""
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

import jwt

API = "https://api.appstoreconnect.apple.com"
BUNDLE_ID = "com.akenory.semsovet"
FAMILY_GROUP = "Семья"  # внутренняя группа TestFlight (architecture.md п. 8) — единственное название, которое печатаем

# Состояния сборки для тестировщиков (buildBetaDetail) — по-русски.
BUILD_STATES = {
    "PROCESSING": "обрабатывается",
    "PROCESSING_EXCEPTION": "ошибка обработки",
    "MISSING_EXPORT_COMPLIANCE": "ждёт ответа про шифрование",
    "READY_FOR_BETA_TESTING": "готова",
    "IN_BETA_TESTING": "у тестировщиков",
    "EXPIRED": "истекла",
    "IN_EXPORT_COMPLIANCE_REVIEW": "Apple проверяет шифрование",
    "READY_FOR_BETA_SUBMISSION": "можно отправить на проверку Apple",
    "WAITING_FOR_BETA_REVIEW": "ждёт проверки Apple",
    "IN_BETA_REVIEW": "Apple проверяет",
    "BETA_REJECTED": "Apple отклонила",
    "BETA_APPROVED": "Apple одобрила",
}
TESTER_STATES = {
    "NOT_INVITED": "приглашение не отправлено",
    "INVITED": "приглашён, ещё не принял",
    "ACCEPTED": "принял приглашение",
    "INSTALLED": "поставил приложение",
    "REVOKED": "доступ отозван",
}
ROLES = {
    "ACCOUNT_HOLDER": "владелец аккаунта",
    "ADMIN": "администратор",
    "APP_MANAGER": "менеджер приложения",
    "DEVELOPER": "разработчик",
    "MARKETING": "маркетинг",
    "SALES": "продажи",
    "FINANCE": "финансы",
    "CUSTOMER_SUPPORT": "поддержка",
    "ACCESS_TO_REPORTS": "отчёты",
    "READ_ONLY": "только чтение",
}

summary_lines: list = []
hints: list = []


def out(line: str = "") -> None:
    print(line)
    summary_lines.append(line)


def token(key_path: str) -> str:
    with open(key_path) as f:
        key = f.read()
    now = int(time.time())
    payload = {"iss": os.environ["ASC_ISSUER_ID"], "iat": now, "exp": now + 900, "aud": "appstoreconnect-v1"}
    return jwt.encode(payload, key, algorithm="ES256", headers={"kid": os.environ["ASC_KEY_ID"], "typ": "JWT"})


class Api:
    def __init__(self, auth: str):
        self.auth = auth

    def get(self, path_or_url: str, params: dict | None = None) -> dict:
        url = path_or_url if path_or_url.startswith("http") else API + path_or_url
        if params:
            url += "?" + urllib.parse.urlencode(params, safe="[],-")
        req = urllib.request.Request(url, headers={"Authorization": f"Bearer {self.auth}"})
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                return json.loads(resp.read())
        except urllib.error.HTTPError as e:
            try:
                errors = json.loads(e.read()).get("errors", [])
                detail = "; ".join(f"{x.get('title', '')}: {x.get('detail', '')}" for x in errors)
            except Exception:
                detail = ""
            raise RuntimeError(f"{e.code} на {url.split('?')[0].replace(API, '')} — {detail}") from None

    def get_all(self, path: str, params: dict | None = None) -> tuple:
        """Все страницы списка: (data, included)."""
        data, included = [], []
        page = self.get(path, params)
        for _ in range(20):
            data += page.get("data", [])
            included += page.get("included", [])
            nxt = page.get("links", {}).get("next")
            if not nxt:
                break
            page = self.get(nxt)
        return data, included


def day(value: str | None) -> str:
    """2026-12-07T15:57:35.000-08:00 → 07.12.2026."""
    if not value:
        return "—"
    y, m, d = value[:10].split("-")
    return f"{d}.{m}.{y}"


def try_get(fn, what: str):
    try:
        return fn()
    except RuntimeError as e:
        out(f"- не удалось прочитать {what}: {e}")
        return None


def main() -> None:
    api = Api(token(sys.argv[1]))

    apps, _ = api.get_all("/v1/apps", {"filter[bundleId]": BUNDLE_ID})
    if not apps:
        out(f"Приложения {BUNDLE_ID} нет в App Store Connect, к которому относится ключ.")
        hints.append("Ключ App Store Connect не видит приложение — проверьте, что в секретах ключ нужной команды.")
        return
    app = apps[0]
    app_id = app["id"]
    out(f"## TestFlight: {app['attributes'].get('name')} ({BUNDLE_ID})")
    out()

    # --- Сборки ---
    builds, included = api.get_all("/v1/builds", {
        "filter[app]": app_id, "sort": "-uploadedDate", "limit": "8",
        "include": "buildBetaDetail,preReleaseVersion",
    })
    builds = builds[:8]
    details = {x["id"]: x["attributes"] for x in included if x["type"] == "buildBetaDetails"}
    versions = {x["id"]: x["attributes"].get("version") for x in included if x["type"] == "preReleaseVersions"}
    out("### Последние сборки")
    out()
    out("| Сборка | Выгружена | Истекает | Обработка | Внутренним | Внешним | Мин. iOS |")
    out("| --- | --- | --- | --- | --- | --- | --- |")
    usable = []  # сборки, которые можно ставить внутренним тестировщикам
    for b in builds:
        a = b["attributes"]
        rel = b.get("relationships", {})
        det = details.get((rel.get("buildBetaDetail", {}).get("data") or {}).get("id"), {})
        ver = versions.get((rel.get("preReleaseVersion", {}).get("data") or {}).get("id"), "?")
        internal = det.get("internalBuildState", "?")
        external = det.get("externalBuildState", "?")
        expired = a.get("expired")
        out(f"| {ver} ({a.get('version')}) | {day(a.get('uploadedDate'))} | "
            f"{'истекла' if expired else day(a.get('expirationDate'))} | {a.get('processingState')} | "
            f"{BUILD_STATES.get(internal, internal)} | {BUILD_STATES.get(external, external)} | {a.get('minOsVersion')} |")
        if not expired and a.get("processingState") == "VALID" and internal in ("READY_FOR_BETA_TESTING", "IN_BETA_TESTING"):
            usable.append(b["id"])
    out()
    build_number = {b["id"]: b["attributes"].get("version") for b in builds}
    if not builds:
        hints.append("В App Store Connect нет ни одной сборки — выгрузка из workflow «iPhone» не доходит.")
    elif not usable:
        latest = builds[0]
        det = details.get(((latest.get("relationships", {}).get("buildBetaDetail", {}).get("data")) or {}).get("id"), {})
        state = det.get("internalBuildState", "?")
        if state == "MISSING_EXPORT_COMPLIANCE":
            hints.append("Последняя сборка ждёт ответа про шифрование: TestFlight → сборка → «Управлять» → «Нет» "
                         "(своего шифрования нет). Поэтому её никому не раздают.")
        else:
            hints.append(f"Нет ни одной готовой для тестировщиков сборки (последняя — «{BUILD_STATES.get(state, state)}», "
                         f"обработка {latest['attributes'].get('processingState')}).")

    # --- Группы ---
    groups, _ = api.get_all("/v1/betaGroups", {"filter[app]": app_id, "limit": "50"})
    out("### Группы TestFlight")
    out()
    if not groups:
        out("Групп нет.")
        hints.append("В TestFlight нет ни одной группы — создайте внутреннюю группу «Семья» и добавьте в неё людей.")
    group_testers: dict = {}  # id тестировщика → [названия групп]
    testers_by_id: dict = {}
    labels = {}
    for n, g in enumerate(groups, 1):
        name = g["attributes"].get("name")
        labels[g["id"]] = f"«{name}»" if name == FAMILY_GROUP else f"группа {n}"
    for g in groups:
        a = g["attributes"]
        label = labels[g["id"]]
        num = label.removeprefix("группа ")
        g_nom, g_in = (f"группа {label}", f"группе {label}") if label.startswith("«") else (label, f"группе {num}")
        internal = a.get("isInternalGroup")
        all_builds = a.get("hasAccessToAllBuilds")
        g_builds, _ = api.get_all(f"/v1/betaGroups/{g['id']}/builds", {"limit": "50"})
        g_build_ids = {x["id"] for x in g_builds}
        live = [x for x in g_builds if not x["attributes"].get("expired")]
        testers, _ = api.get_all(f"/v1/betaGroups/{g['id']}/betaTesters", {"limit": "200"})
        for t in testers:
            testers_by_id[t["id"]] = t
            group_testers.setdefault(t["id"], []).append(label)
        kind = "внутренняя" if internal else "внешняя"
        out(f"**{label[0].upper() + label[1:]}** — {kind}; тестировщиков: {len(testers)}")
        if internal:
            out(f"- все сборки сразу: {'да' if all_builds else 'нет — сборки добавляются в группу вручную'}")
        nums = ", ".join(str(x["attributes"].get("version")) for x in g_builds[:10]) or "нет"
        out(f"- сборки в группе (без истёкших: {len(live)}): {nums}")
        if not internal:
            link = a.get("publicLinkEnabled")
            limit = f", не больше {a.get('publicLinkLimit')}" if a.get("publicLinkLimitEnabled") else ""
            out(f"- открытая ссылка: {'включена' + limit if link else 'выключена'}")
        states: dict = {}
        for t in testers:
            st = t["attributes"].get("state", "?")
            states[st] = states.get(st, 0) + 1
        if states:
            out("- тестировщики: " + ", ".join(f"{TESTER_STATES.get(k, k)} — {v}" for k, v in states.items()))
        out()

        auto = (f"Чтобы новые сборки приходили сами — в группе включить «Автоматически раздавать» "
                f"(Enable automatic distribution); если такого переключателя нет — пересоздать группу с этой галочкой.")
        if internal and not all_builds and not live:
            hints.append(f"Во внутренней {g_in} нет ни одной действующей сборки — поэтому приглашение "
                         f"отвечает «не принимает новых тестировщиков». TestFlight → {g_nom} → «Сборки» → "
                         f"«+» → последняя сборка. {auto}")
        elif internal and not all_builds and usable and usable[0] not in g_build_ids:
            hints.append(f"В {g_in} нет последней сборки ({build_number.get(usable[0])}), тестировщики видят "
                         f"только старые. TestFlight → {g_nom} → «Сборки» → «+». {auto}")
        if not internal and not live and (testers or a.get("publicLinkEnabled")):
            via = "открытая ссылка и приглашения отвечают" if a.get("publicLinkEnabled") else "приглашение отвечает"
            hints.append(f"Во внешней {g_in} нет сборки, поэтому {via} «не принимает новых тестировщиков». "
                         f"Внешним сборку сначала проверяет Apple (до 1–2 дней, проверяющему нужен вход в приложение). "
                         f"Для семьи проще внутренняя группа «{FAMILY_GROUP}»; ссылку этой группы лучше выключить.")
        if not internal and a.get("publicLinkLimitEnabled") and a.get("publicLinkLimit") is not None \
                and len(testers) >= a.get("publicLinkLimit"):
            hints.append(f"Во внешней {g_in} набран предел открытой ссылки ({a.get('publicLinkLimit')}).")

    # Тестировщики приложения, которых нет ни в одной группе (добавлены к сборке поштучно).
    app_testers = try_get(lambda: api.get_all("/v1/betaTesters", {"filter[apps]": app_id, "limit": "200"})[0],
                          "тестировщиков приложения") or []
    for t in app_testers:
        testers_by_id.setdefault(t["id"], t)

    # --- Люди App Store Connect ---
    users = try_get(lambda: api.get_all("/v1/users", {"limit": "200"})[0], "пользователей") or []
    invites = try_get(lambda: api.get_all("/v1/userInvitations", {"limit": "200"})[0], "приглашения") or []
    email_of_tester = {tid: (t["attributes"].get("email") or "").lower() for tid, t in testers_by_id.items()}
    tester_by_email = {e: tid for tid, e in email_of_tester.items() if e}

    out("### Люди в App Store Connect")
    out()
    out("Под номерами, без имён и почт (журнал открытый). Внутренний тестировщик — это пользователь App Store Connect "
        "с доступом к приложению, добавленный в группу.")
    out()
    matched_testers = set()
    for i, u in enumerate(users, 1):
        a = u["attributes"]
        roles = ", ".join(ROLES.get(r, r) for r in a.get("roles", []))
        if a.get("allAppsVisible"):
            access = "все приложения"
            sees = True
        else:
            visible = try_get(lambda: api.get_all(f"/v1/users/{u['id']}/visibleApps", {"limit": "200"})[0],
                              f"приложения пользователя {i}") or []
            sees = any(x["id"] == app_id for x in visible)
            access = "Семсовет есть среди его приложений" if sees else "Семсовета нет среди его приложений"
        tid = tester_by_email.get((a.get("username") or "").lower())
        if tid:
            matched_testers.add(tid)
            st = testers_by_id[tid]["attributes"].get("state", "?")
            where = ", ".join(f"«{x}»" for x in group_testers.get(tid, [])) or "ни в одной группе"
            tester = f"тестировщик Семсовета ({where}): {TESTER_STATES.get(st, st)}"
            if st in ("INVITED", "NOT_INVITED"):
                hints.append(f"Пользователь {i} ({roles}) в группе, но приглашение TestFlight не принял: на его iPhone "
                             f"открыть письмо «…invited you to test Семсовет» и нажать «View in TestFlight»; письма нет — "
                             f"TestFlight → {where} → человек → «Отправить приглашение повторно» (Resend Invitation).")
        else:
            tester = "не тестировщик Семсовета"
        out(f"- пользователь {i}: {roles}; доступ — {access}; {tester}")
        if not sees:
            hints.append(f"У пользователя {i} ({roles}) нет доступа к Семсовету, поэтому его нельзя добавить во "
                         f"внутреннюю группу: Пользователи и доступ → человек → «Приложения» → добавить «Семсовет» "
                         f"(или «Все приложения»).")
        elif not tid:
            hints.append(f"Пользователь {i} ({roles}) не в группе TestFlight Семсовета: TestFlight → «Семья» → "
                         f"«Тестировщики» → «+».")
    if not users:
        out("- список пользователей недоступен")
    out()

    if invites:
        out("### Приглашения в App Store Connect, которые ещё не приняты")
        out()
        for i, inv in enumerate(invites, 1):
            a = inv["attributes"]
            roles = ", ".join(ROLES.get(r, r) for r in a.get("roles", []))
            apps_note = "все приложения" if a.get("allAppsVisible") else "выбранные приложения"
            out(f"- приглашение {i}: {roles}; {apps_note}; действует до {day(a.get('expirationDate'))}")
        out()
        hints.append(f"Не приняты приглашения в App Store Connect: {len(invites)}. Пока человек не примет письмо "
                     f"«You've been invited to App Store Connect» (войти тем Apple ID, что в TestFlight на iPhone), "
                     f"во внутреннюю группу его не добавить. Истёкшее — отправить заново: Пользователи и доступ.")

    outsiders = [t for tid, t in testers_by_id.items() if tid not in matched_testers]
    if outsiders:
        out("### Тестировщики не из App Store Connect (внешние)")
        out()
        for i, t in enumerate(outsiders, 1):
            a = t["attributes"]
            st = a.get("state", "?")
            where = ", ".join(f"«{x}»" for x in group_testers.get(t["id"], [])) or "ни в одной группе"
            how = {"EMAIL": "по почте", "PUBLIC_LINK": "по открытой ссылке"}.get(a.get("inviteType"), a.get("inviteType"))
            out(f"- тестировщик {i}: {where}; {how}; {TESTER_STATES.get(st, st)}")
        out()


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        out(f"Ошибка: {e}")
        print(f"::error title=TestFlight::{e}")
        code = 1
    else:
        code = 0
    out("### Что поправить")
    out()
    if hints:
        for h in hints:
            out(f"- {h}")
            print(f"::warning title=TestFlight::{h}")
    elif code == 0:
        out("- Со стороны App Store Connect всё в порядке. Если на iPhone всё равно «не принимает новых "
            "тестировщиков» — в TestFlight на iPhone вход не тем Apple ID, на который пришло приглашение "
            "(TestFlight → фото профиля / App Store → Apple ID).")
        print("::notice title=TestFlight::Со стороны App Store Connect всё в порядке — подробности в Summary")
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a") as f:
            f.write("\n".join(summary_lines) + "\n")
    sys.exit(code)
