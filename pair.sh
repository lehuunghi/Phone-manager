#!/bin/bash
set -eu
umask 077
systemctl is-active --quiet phone-manager
python3 - <<'PY'
import os,secrets,time,tempfile
folder='/run/phone-manager'
code=f'{secrets.randbelow(1000000):06d}'
with tempfile.NamedTemporaryFile(mode='w',dir=folder,delete=False) as f:
    f.write(f'{int(time.time())+120} {code} 5')
    os.fchmod(f.fileno(),0o644)
os.replace(f.name,folder+'/pair')
print('Mã một lần (120 giây):',code)
PY
