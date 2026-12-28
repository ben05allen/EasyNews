#!/usr/bin/env bash
# Install for the current user. Pass the Android phone's Tailscale IPv4 address.
set -euo pipefail
cd "$(dirname "$0")/.."
host=$(tailscale ip -4)
phone=${1:?Supply the Android device Tailscale IPv4 address}
python3 - "$host" "$phone" <<'PY'
import ipaddress, sys
for value in sys.argv[1:]:
    if ipaddress.IPv4Address(value) not in ipaddress.IPv4Network("100.64.0.0/10"):
        raise SystemExit("Expected Tailscale IPv4 addresses")
PY

umask 077
state="$HOME/.local/share/easynews"
units="$HOME/.config/systemd/user"
resources="$state/android-res"
mkdir -p "$state" "$units" "$resources"/{raw,xml}
if [[ ! -e "$state/server.key" ]]; then
    openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 -out "$state/server.key"
fi
if [[ ! -e "$state/server.crt" ]] ||
   ! openssl x509 -in "$state/server.crt" -checkend 2592000 -noout >/dev/null ||
   ! openssl x509 -in "$state/server.crt" -noout -ext subjectAltName | grep -Fxq "    IP Address:$host"; then
    openssl req -new -x509 -key "$state/server.key" -days 730 -subj "/CN=Easy News" \
        -addext "subjectAltName=IP:$host" -addext "extendedKeyUsage=serverAuth" \
        -out "$state/server.crt"
fi
printf 'SERVER_IP=%s\nPHONE_IP=%s\n' "$host" "$phone" > "$state/server.env"
install -m 600 server/easynews.py "$state/easynews.py"
install -m 600 server/easynews.service "$units/easynews.service"

# Host-specific HTTPS trust for the optional personal build. No default API URL.
install -m 600 "$state/server.crt" "$resources/raw/easynews_server.crt"
sed '/<\/network-security-config>/d' app/src/main/res/xml/network_security_config.xml > "$resources/xml/network_security_config.xml"
cat >> "$resources/xml/network_security_config.xml" <<EOF
    <domain-config cleartextTrafficPermitted="false">
        <domain includeSubdomains="false">$host</domain>
        <trust-anchors>
            <certificates src="@raw/easynews_server" />
        </trust-anchors>
    </domain-config>
</network-security-config>
EOF

systemctl --user daemon-reload
systemctl --user enable easynews.service
systemctl --user restart easynews.service
echo "Easy News API configured at https://$host:8081"
