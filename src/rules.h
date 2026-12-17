#ifndef RULES_H
#define RULES_H

#include "game.h"

bool rulesIsValidMove(const GameState *game, const Move *move);
int rulesGenerateMoves(const GameState *game, Move *moves, int capacity);
bool rulesApplyMove(GameState *game, const Move *move);
bool rulesCanBearOff(const GameState *game, Player player);
bool rulesAllDiceUsed(const GameState *game);
int rulesConsumeDie(GameState *game, int die);

#endif
