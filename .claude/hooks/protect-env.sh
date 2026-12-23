#!/usr/bin/env bash

block() {
  echo "$1" >&2
  exit 2
}

command -v jq >/dev/null || block "protect-env: jq is not installed, so the call can't be checked."

input=$(cat)
paths=$(jq -r '.tool_input | .file_path, .path, .glob | strings' <<<"$input") &&
  cmd=$(jq -r '.tool_input.command // empty' <<<"$input") ||
  block "protect-env: could not parse the hook input."

cmd=$(tr '[:upper:]' '[:lower:]' <<<"$cmd")

if [[ $cmd == *"git commit"* ]]; then
  cmd=$(sed -E -e 's/-a?m[[:space:]]*"[^"$`\]*"//g' -e "s/-a?m[[:space:]]*'[^']*'//g" <<<"$cmd")
fi

targets=$(printf '%s\n%s\n' "$paths" "$cmd" | tr '[:upper:]' '[:lower:]' | sed 's/\.env\.example//g')

if grep -qE '(^|[^[:alnum:]_])\.env($|[^[:alnum:]_])' <<<"$targets"; then
  block "Blocked: .env holds secrets. Don't read or edit it; ask the user to make the change. .env.example is allowed."
fi

exit 0
