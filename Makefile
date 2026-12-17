GCC=C:/WinLibs/mingw64/bin/gcc.exe
RAYLIB=C:/raylib/raylib-5.5_win64_mingw-w64
CFLAGS=-std=c11 -Wall -Wextra -Wpedantic -I$(RAYLIB)/include -Isrc
LIBS=-L$(RAYLIB)/lib -lraylib -lopengl32 -lgdi32 -lwinmm

all: tavla.exe

tavla.exe: src/main.c src/game.c src/rules.c src/themes.c
	$(GCC) $(CFLAGS) src/main.c src/game.c src/rules.c src/themes.c $(LIBS) -o $@

tests.exe: src/tests.c src/game.c src/rules.c
	$(GCC) $(CFLAGS) src/tests.c src/game.c src/rules.c $(LIBS) -o $@

test: tests.exe
	./tests.exe

clean:
	cmd /c del /q tavla.exe tests.exe 2>nul
