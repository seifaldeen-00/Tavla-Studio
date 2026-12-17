#ifndef GAME_H
#define GAME_H

#include <stdbool.h>

#define BOARD_POINTS 24
#define CHECKERS_PER_PLAYER 15

typedef enum { PLAYER_WHITE = 0, PLAYER_BLACK = 1 } Player;
typedef enum { GAME_SETUP, GAME_ROLL, GAME_MOVE, GAME_CONFIRM, GAME_OVER } GamePhase;

typedef struct {
    int board[BOARD_POINTS];
    int bar[2];
    int borne_off[2];
    Player side;
    int dice[4];
    int dice_count;
    bool die_used[4];
    GamePhase phase;
    int turn_moves;
    bool opening_roll;
} GameState;

typedef struct {
    int origin;
    int destination;
    int die;
    int die_index;
    bool hit;
} Move;

typedef struct {
    int board[BOARD_POINTS];
    int bar[2];
    int borne_off[2];
    Player side;
    int dice[4];
    int dice_count;
    bool die_used[4];
    GamePhase phase;
    int turn_moves;
    bool opening_roll;
} GameSnapshot;

void gameReset(GameState *game);
void gameSnapshot(const GameState *game, GameSnapshot *snapshot);
void gameRestore(GameState *game, const GameSnapshot *snapshot);
bool gameValidate(const GameState *game);
int gameCalculatePips(const GameState *game, Player player);
bool gameIsWinner(const GameState *game, Player player);

#endif
