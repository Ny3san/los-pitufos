# A second player that only stands there: python rival.py
import socket,struct,zlib,threading,time
def vi(n):
    n&=0xffffffff; o=b''
    while True:
        b=n&127; n>>=7; o+=bytes([b|(128 if n else 0)])
        if not n: return o
def rd(d,i):
    n=k=0
    while True:
        b=d[i]; i+=1; n|=(b&127)<<k; k+=7
        if b<128: return n,i
def st(t): t=t.encode(); return vi(len(t))+t
c=socket.create_connection(("127.0.0.1",25599)); comp=None; L=threading.Lock()
def send(d):
    with L:
        if comp is not None: d=(vi(0)+d) if len(d)<comp else vi(len(d))+zlib.compress(d)
        c.sendall(vi(len(d))+d)
def ex(n):
    b=b''
    while len(b)<n:
        x=c.recv(n-len(b))
        if not x: raise SystemExit("closed")
        b+=x
    return b
def recv():
    n=k=0
    while True:
        b=ex(1)[0]; n|=(b&127)<<k; k+=7
        if b<128: break
    d=ex(n)
    if comp is not None:
        m,i=rd(d,0); d=zlib.decompress(d[i:]) if m else d[i:]
    return rd(d,0)+(d,)
send(vi(0)+vi(47)+st("localhost")+struct.pack(">H",25599)+vi(2)); send(vi(0)+st("Rival"))
while True:
    i,o,d=recv()
    if i==3: comp=rd(d,o)[0]
    elif i==2: break
    else: raise SystemExit((i,d))
print("in",flush=True)
def fly():
    while True: time.sleep(.05); send(vi(3)+b'\1')
go=False
while True:
    i,o,d=recv()
    if i==0: send(vi(0)+vi(rd(d,o)[0]))
    elif i==8:
        x,y,z,a,b=struct.unpack(">dddff",d[o:o+32]); send(vi(6)+struct.pack(">dddff?",x,y,z,a,b,False))
        if not go: go=True; threading.Thread(target=fly,daemon=True).start()
    elif i==0x32: send(vi(0xf)+d[o:o+3]+b'\1')
    elif i==6 and struct.unpack(">f",d[o:o+4])[0]<=0: send(vi(0x16)+vi(0))
    elif i==0x40: print("kick",d[o:],flush=True)
