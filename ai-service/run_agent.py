import sys, io, os
os.environ['PYTHONIOENCODING'] = 'utf-8'
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(_HERE, 'site-packages311'))
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')
sys.stderr = io.TextIOWrapper(sys.stderr.buffer, encoding='utf-8', errors='replace')
import uvicorn
uvicorn.run('agent_main:app', host='127.0.0.1', port=8001, log_level='info')
