import socket
res = []
for p in (8080, 5173, 8001):
    s = socket.socket(); s.settimeout(1)
    try:
        s.connect(('127.0.0.1', p)); res.append(f'{p}: OPEN')
    except Exception:
        res.append(f'{p}: CLOSED')
    finally:
        s.close()
open(r'D:\Study\JAVA\medica-project\hospital\p.txt', 'w').write('\n'.join(res))
