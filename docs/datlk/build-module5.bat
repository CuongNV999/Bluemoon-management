@echo off
setlocal
cd /d "%~dp0\..\.."
set "OUT=%CD%\target\datlk-module5"
call mvn -B compile dependency:copy-dependencies -DincludeScope=runtime "-DoutputDirectory=%OUT%\lib"
if errorlevel 1 exit /b 1
if not exist "%OUT%\config" mkdir "%OUT%\config"
jar --create --file "%OUT%\app.jar" --main-class com.bluemoon.controller.module5_payment.PaymentModuleLauncher -C target\classes .
if errorlevel 1 exit /b 1
copy /y src\main\resources\db.properties.example "%OUT%\config\db.properties.example" >nul
> "%OUT%\run.bat" echo @echo off
>> "%OUT%\run.bat" echo cd /d "%%~dp0"
>> "%OUT%\run.bat" echo if not exist config\db.properties ^(
>> "%OUT%\run.bat" echo   echo Hay copy config\db.properties.example thanh config\db.properties va cau hinh DB rieng.
>> "%OUT%\run.bat" echo   pause
>> "%OUT%\run.bat" echo   exit /b 1
>> "%OUT%\run.bat" echo ^)
>> "%OUT%\run.bat" echo java -cp "config;app.jar;lib/*" com.bluemoon.controller.module5_payment.PaymentModuleLauncher %%*
echo Da build Module 5 tai %OUT%
echo Can JDK 17+; hay build tren Windows de Maven tai thu vien JavaFX Windows.
endlocal
