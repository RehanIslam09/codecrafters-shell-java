cd /d %~dp0
javac src\main\java\Main.java
if exist stdin.txt del /f /q stdin.txt
(echo echo hi ^> foo.txt) > stdin.txt
echo exit >> stdin.txt
java -cp src\main\java Main < stdin.txt
if exist foo.txt type foo.txt
