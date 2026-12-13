import urllib.request as u, urllib.error, os, threading, time
os.environ['PHONE_TOKEN']='a'*64
import relay
server=relay.Server(('127.0.0.1',0),relay.Relay)
threading.Thread(target=server.serve_forever,daemon=True).start()
def req(path,method='GET',payload=None,token='a'*64):
    r=u.Request('http://127.0.0.1:%d/'%server.server_port+path,payload,{'Authorization':'Bearer '+token},method=method)
    try:
        with u.urlopen(r) as response:
            return response.status,response.read()
    except urllib.error.HTTPError as e:
        return e.code,b''
data=os.urandom(120)
assert req('A',token='bad')[0]==403
assert req('A','POST',data)[0]==204
assert req('A')==(200,data)
assert req('B')[0]==204
assert req('draftB','POST',data)[0]==204
assert req('draftB')==(200,data)
assert req('A','DELETE')[0]==204
assert req('A')[0]==204
relay.cache['/draftB']=(time.monotonic()-46,data)
server.service_actions()
assert req('draftB')[0]==204
import tempfile
os.environ['PHONE_KEY']='b'*64
with tempfile.TemporaryDirectory() as tmp:
    relay.pair_file=tmp+'/pair'
    def issue(delta=120):
        with open(relay.pair_file,'w') as f: f.write(f'{int(time.time())+delta} 012345 5')
    issue()
    assert req('pair','POST',b'012345')==(200,b'b'*64)
    assert req('pair','POST',b'012345')[0]==403
    issue(-1)
    assert req('pair','POST',b'012345')[0]==403
    issue()
    for i in range(5): assert req('pair','POST',b'111111')[0]==403
    assert req('pair','POST',b'012345')[0]==403
server.shutdown()
print('OK')
