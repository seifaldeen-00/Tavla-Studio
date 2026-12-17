GCC ?= C:/WinLibs/mingw64/bin/gcc.exe
RAYLIB ?= C:/raylib/raylib-5.5_win64_mingw-w64
MINGW_MAKE ?= C:/WinLibs/mingw64/bin/mingw32-make.exe
EMSDK_PATH ?= $(LOCALAPPDATA)/TavlaStudio/emsdk-3.1.64
RAYLIB_SOURCE ?= $(LOCALAPPDATA)/TavlaStudio/raylib-5.5
WEB_OUTPUT ?= dist/web
RELEASE_OUTPUT ?= dist/release
CFLAGS=-std=c11 -Wall -Wextra -Wpedantic -I$(RAYLIB)/include -Isrc
LIBS=-L$(RAYLIB)/lib -lraylib -lopengl32 -lgdi32 -lwinmm

.PHONY: all clean test package-desktop web web-test

all: tavla.exe

tavla.exe: src/main.c src/game.c src/rules.c src/themes.c src/board_layout.c src/computer.c
	$(GCC) $(CFLAGS) src/main.c src/game.c src/rules.c src/themes.c src/board_layout.c src/computer.c $(LIBS) -o $@
	cmd /c if not exist raylib.dll copy /Y "$(RAYLIB)/lib/raylib.dll" raylib.dll

tests.exe: src/tests.c src/game.c src/rules.c src/board_layout.c src/computer.c
	$(GCC) $(CFLAGS) src/tests.c src/game.c src/rules.c src/board_layout.c src/computer.c -o $@

test: tests.exe
	./tests.exe

package-desktop: all
	powershell -NoProfile -ExecutionPolicy Bypass -File tools/package-desktop.ps1 -RaylibPath "$(RAYLIB)" -OutputPath "$(RELEASE_OUTPUT)"

web: package-desktop
	powershell -NoProfile -ExecutionPolicy Bypass -File tools/build-web.ps1 -EmsdkPath "$(EMSDK_PATH)" -RaylibSource "$(RAYLIB_SOURCE)" -MakePath "$(MINGW_MAKE)" -OutputPath "$(WEB_OUTPUT)"

web-test:
	powershell -NoProfile -ExecutionPolicy Bypass -File tools/test-wasm.ps1 -EmsdkPath "$(EMSDK_PATH)"

clean:
	cmd /c del /q tavla.exe tests.exe 2>nul
