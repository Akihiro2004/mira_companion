#!/bin/sh
# Builds Mira on Windows (Git Bash): sh build.sh          app/Mira.jar and app/Mira.exe
#                                    sh build.sh setup    and build/Mira-Setup-<version>.exe
# Needs a JDK (JDK=...), Clang or another MSVC-like compiler with the Windows SDK, Inno Setup 6 and a Java 8 runtime in app/jre.
set -e; cd "$(dirname "$0")"
JDK="${JDK:-$(ls -d "/c/Program Files/Microsoft/jdk-"* | tail -1)}"; export PATH="$JDK/bin:/c/Program Files/LLVM/bin:$PATH"
RC="$(ls -d "/c/Program Files (x86)/Windows Kits/10/bin/"10*/x64/rc.exe | tail -1)"
V="$(sed -n 's/^version=//p' source/resources/app.properties | tr -d '\r')"
rm -rf build/classes build/java; mkdir -p build/classes build/java

cp -r source/resources/. build/classes/; cp -r source/src/. build/java/; find build/java -name '*.java' > build/files.txt
javac -encoding UTF-8 -nowarn -Xlint:none -source 8 -target 8 -bootclasspath "app/jre/lib/rt.jar;app/jre/lib/ext/nashorn.jar;app/jre/lib/jce.jar;app/jre/lib/jsse.jar" -cp "app/lib/jna.jar;app/lib/jna-platform.jar" -d build/classes @build/files.txt
jar cfm app/Mira.jar source/MANIFEST.MF -C build/classes .

MSYS_NO_PATHCONV=1 "$RC" /nologo /c65001 /d "VER_NUM=$(echo "$V" | tr . ,),0" /d "VER_TEXT=\"$V\"" /fo build/mira.res windows/mira.rc
clang -O2 -municode -I "$JDK/include" -I "$JDK/include/win32" -o app/Mira.exe windows/launcher.c build/mira.res -luser32 -lshell32 -Xlinker /subsystem:windows
clang++ -O2 -std=c++17 -D_WIN32_WINNT=0x0A00 -DUNICODE -shared -fms-runtime-lib=static -o app/lib/eyes.dll windows/eyes.cpp -lole32 -loleaut32 -luser32 -lshell32; rm -f app/lib/eyes.lib app/lib/eyes.exp
echo "Mira $V built"
[ "$1" = setup ] || exit 0
MSYS_NO_PATHCONV=1 "/c/Program Files (x86)/Inno Setup 6/ISCC.exe" /Qp "/DVersion=$V" windows/setup.iss
ls -la build/Mira-Setup-"$V".exe
