#!/usr/bin/env bash

block() {
  echo "$1" >&2
  exit 2
}

command -v jq >/dev/null || block "protect-files: jq is not installed, so the call can't be checked."

input=$(cat)
tool=$(jq -r '.tool_name // empty' <<<"$input") &&
  file=$(jq -r '.tool_input.file_path // empty' <<<"$input") &&
  paths=$(jq -r '.tool_input | .file_path, .path, .glob | strings' <<<"$input") &&
  cmd=$(jq -r '.tool_input.command // empty' <<<"$input") ||
  block "protect-files: could not parse the hook input."

cmd=$(tr '[:upper:]' '[:lower:]' <<<"$cmd")

if [[ $cmd == *"git commit"* ]]; then
  cmd=$(sed -E -e 's/-a?m[[:space:]]*"[^"$`\]*"//g' -e "s/-a?m[[:space:]]*'[^']*'//g" <<<"$cmd")
fi

targets=$(printf '%s\n%s\n' "$paths" "$cmd" | tr '[:upper:]' '[:lower:]' | sed 's/\.env\.example//g')

if grep -qE '(^|[^[:alnum:]_])\.env($|[^[:alnum:]_])' <<<"$targets"; then
  block "Blocked: .env holds secrets. Don't read or edit it; ask the user to make the change. .env.example is allowed."
fi

if grep -qE '(^|[^[:alnum:]_])server\.key($|[^[:alnum:]_])' <<<"$targets"; then
  block "Blocked: server.key is the server's private RSA key. Don't read, change or delete it; ask the user."
fi

if [[ $tool == Edit || $tool == Write ]] && [[ $file == */db/migration/V*.sql ]]; then
  root=${CLAUDE_PROJECT_DIR:-$(pwd)}
  if git -C "$root" cat-file -e "origin/master:${file#"$root"/}" 2>/dev/null; then
    block "Blocked: this migration is already published. Changing it breaks the Flyway checksum of existing databases. Add a new migration instead."
  fi
fi

exit 0
