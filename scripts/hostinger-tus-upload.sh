#!/bin/bash
# usage: up.sh <url> <auth> <rest> <file> <remote-name>
U="$1"; A="$2"; R="$3"; F="$4"; N="$5"; S=$(stat -c%s "$F")
curl -sS -o /dev/null -w 'POST %{http_code}\n' -X POST "$U/$N?override=true" -H "X-Auth: $A" -H "X-Auth-Rest: $R" -H "Tus-Resumable: 1.0.0" -H "Upload-Length: $S" -H "Upload-Offset: 0"
curl -sS -o /dev/null -w 'PATCH %{http_code}\n' -X PATCH "$U/$N?override=true" -H "X-Auth: $A" -H "X-Auth-Rest: $R" -H "Tus-Resumable: 1.0.0" -H "Content-Type: application/offset+octet-stream" -H "Upload-Offset: 0" --data-binary "@$F"
