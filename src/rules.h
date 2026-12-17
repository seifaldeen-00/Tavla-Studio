#ifndef RULES_H
#define RULES_H

#include "game.h"
#include <stddef.h>

#define RULES_MAX_TURN_MOVES 4

typedef struct {
    Move moves[RULES_MAX_TURN_MOVES];
    int count;
} Turn;

typedef enum {
    RULES_TURNS_READY,
    RULES_TURNS_NO_MOVES,
    RULES_TURNS_COMPLETE,
    RULES_TURNS_CAPACITY_EXCEEDED,
    RULES_TURNS_INVALID_INPUT
} RulesTurnStatus;

bool rulesIsValidMove(const GameState *game, const Move *move);
int rulesGenerateMoves(const GameState *game, Move *moves, int capacity);
RulesTurnStatus rulesGenerateTurns(const GameState *game, Turn *turns,
                                   size_t capacity, size_t *turn_count);
bool rulesApplyMove(GameState *game, const Move *move);
bool rulesCanBearOff(const GameState *game, Player player);
bool rulesAllDiceUsed(const GameState *game);

#endif
