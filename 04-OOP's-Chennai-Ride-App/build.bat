@echo off
if not exist out mkdir out
dir /s /B src\*.java > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
if %errorlevel% neq 0 exit /b %errorlevel%
del sources.txt

echo Running ChennaiRideApp...
java -cp out com.ridehailing.app.ChennaiRideApp
if %errorlevel% neq 0 exit /b %errorlevel%

echo.
echo Running SelfCheck...
java -cp out com.ridehailing.check.SelfCheck
