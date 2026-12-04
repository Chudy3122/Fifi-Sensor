@echo off
cd /d "%~dp0"
for /d %%U in ("C:\Program Files\Unity\Hub\Editor\*") do set "JDK=%%U\Editor\Data\PlaybackEngines\AndroidPlayer\OpenJDK"
if defined FIFI_JDK set "JDK=%FIFI_JDK%"
if not exist build\pc .venv\Scripts\python build.py --preview
start "" "%JDK%\bin\javaw.exe" -cp build\pc pl.fifisensor.dash.Simulator
