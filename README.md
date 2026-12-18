# Claude Phone

Claude Code fragt um Erlaubnis → Benachrichtigung aufs Handy mit **Erlauben / Ablehnen**. Claude fertig → Benachrichtigung.
Kein eigener Server nötig: Handy-App und PC-Hook reden über ein ntfy-Topic (Standard `ntfy.sh`, per Feld in der App auch eigener Server).

## 1. APK bauen
- **GitHub:** Ordner in ein (privates) Repo pushen → Actions → "APK bauen" → Artifact `claude-phone-apk`.
- **Android Studio:** Ordner öffnen → Build → Build APK. Oder `./gradlew assembleRelease` → `app/build/outputs/apk/release/`.

## 2. Handy
APK installieren (Installation aus unbekannten Quellen erlauben), App öffnen → **Speichern & starten** → Benachrichtigungen erlauben →
**Akku-Optimierung ausschalten** → **PC-Konfiguration kopieren**.

## 3. PC (Node 18+ nötig)
1. `pc/claude-phone-hook.mjs` nach `~/.claude/` kopieren.
2. Kopierten Text als `~/.claude/phone.json` speichern. Optional `"wait": 90` (Sekunden, so lange wartet Claude auf das Handy, danach fragt er normal am PC).
3. In `~/.claude/settings.json` ergänzen:

```json
{
  "hooks": {
    "PermissionRequest": [{ "hooks": [{ "type": "command", "command": "node ~/.claude/claude-phone-hook.mjs ask", "timeout": 100 }] }],
    "Stop": [{ "hooks": [{ "type": "command", "command": "node ~/.claude/claude-phone-hook.mjs done", "timeout": 15 }] }]
  }
}
```
Test des Hooks ohne Handy: `node pc/test.mjs`.

## Hinweise
- Das Topic ist das Passwort. Auf `ntfy.sh` läuft der Inhalt der Anfragen (z. B. Shell-Befehle) über einen fremden Server → sensible Projekte besser mit selbst gehostetem ntfy (https) und dessen URL in der App.
- `AskUserQuestion` (Auswahlfragen) wird nur gemeldet, beantwortet wird weiter am PC.
