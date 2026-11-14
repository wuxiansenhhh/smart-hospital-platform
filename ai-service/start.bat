@echo off
cd /d D:\Study\JAVA\medica-project\hospital\ai-service
D:\Study\Software\anaconda\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
