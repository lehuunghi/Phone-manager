#!/bin/bash
set -eu
umask 077
install -d -m 755 /opt/phone-manager
install -m 644 relay.py /opt/phone-manager/relay.py
if [ ! -e /etc/phone-manager.key ]; then
 openssl rand -hex 32 > /etc/phone-manager.key
fi
secret=$(cat /etc/phone-manager.key)
printf 'PHONE_TOKEN=%s\n' "$(printf 'auth:%s' "$secret" | sha256sum | cut -d' ' -f1)" >/etc/phone-manager.env
printf "PHONE_KEY=%s\n" "$secret" >>/etc/phone-manager.env
cat >/etc/systemd/system/phone-manager.service <<'UNIT'
[Unit]
Description=Phone Manager relay
After=network.target
[Service]
DynamicUser=yes
RuntimeDirectory=phone-manager
RuntimeDirectoryMode=0700
EnvironmentFile=/etc/phone-manager.env
ExecStart=/usr/bin/python3 /opt/phone-manager/relay.py
Restart=on-failure
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=true
PrivateTmp=true
[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
systemctl enable phone-manager
systemctl restart phone-manager
systemctl is-active phone-manager
