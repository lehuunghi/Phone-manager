"""Run behind an HTTPS reverse proxy. Only the latest encrypted snapshot per device."""
import os, time, threading, hmac
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

secret = os.environ['PHONE_TOKEN']
assert len(secret) >= 32
cache = {}
pair_file = '/run/phone-manager/pair'

def redeem(pin):
    with lock:
        try:
            with open(pair_file) as source:
                expiry, expected, tries = source.read().split()
            os.unlink(pair_file)
            if time.time() >= int(expiry):
                return None
            if hmac.compare_digest(expected.encode(),pin):
                return os.environ['PHONE_KEY'].encode()
            if int(tries)>1:
                with open(pair_file,'x') as target:
                    target.write(f'{expiry} {expected} {int(tries)-1}')
        except (OSError, ValueError, KeyError):
            pass
    return None

lock = threading.Lock()

class Relay(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.0'
    def handle_request(self):
        self.connection.settimeout(12)
        if self.path=='/pair' and self.command=='POST':
            if self.headers.get('Content-Length')!='6':
                return self.send_error(400)
            key=redeem(self.rfile.read(6))
            if not key:
                return self.send_error(403)
            self.send_response(200)
            self.send_header('Cache-Control','no-store')
            self.send_header('Content-Length',str(len(key)))
            self.end_headers()
            self.wfile.write(key)
            return
        if self.path not in ('/A', '/B', '/draftA', '/draftB'):
            return self.send_error(404)
        if not hmac.compare_digest(self.headers.get('Authorization','').encode(), ('Bearer '+secret).encode()):
            return self.send_error(403)
        data = b''
        if self.command == 'POST':
            size = self.headers.get('Content-Length','')
            if not size.isascii() or not size.isdecimal() or len(size)>7 or not 28<=int(size)<=1048576:
                return self.send_error(413)
            data = self.rfile.read(int(size))
            if len(data)!=int(size):
                return self.send_error(400)
        with lock:
            if self.command=='POST':
                cache[self.path]=(time.monotonic(),data)
                data=b''
            elif self.command=='DELETE':
                cache.pop(self.path,None)
            else:
                data=cache.get(self.path,(0,b''))[1]
        self.send_response(200 if data else 204)
        self.send_header('Cache-Control','no-store')
        self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        self.wfile.write(data)
    do_GET = do_POST = do_DELETE = handle_request

class Server(ThreadingHTTPServer):
    def service_actions(self):
        with lock:
            for key,(stamp,_) in list(cache.items()):
                if time.monotonic()-stamp>=45:
                    del cache[key]

if __name__=='__main__':
    Server(('127.0.0.1',8765),Relay).serve_forever()
