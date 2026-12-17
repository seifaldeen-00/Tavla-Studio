#ifndef COMPUTER_H
#define COMPUTER_H

#include "rules.h"
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

typedef uint32_t (*ComputerRandomSource)(void *context);

typedef enum {
    COMPUTER_CHOICE_OK,
    COMPUTER_CHOICE_NO_TURNS,
    COMPUTER_CHOICE_INVALID_INPUT,
    COMPUTER_CHOICE_ILLEGAL_TURN
} ComputerChoiceStatus;

typedef struct {
    int borne_off;
    int hits;
    int new_protected_points;
    int new_adjacent_pairs;
    int pips_advanced;
    int new_blots;
    int broken_home_points;
    int total;
    int final_blots;
    int expected_blots_hit_per_100_rolls;
    int risk_penalty;
    int hard_total;
    bool immediate_win;
} ComputerScore;

ComputerChoiceStatus computerChooseEasyTurn(const Turn *turns, size_t turn_count,
                                             ComputerRandomSource random_source,
                                             void *random_context, Turn *chosen);
ComputerChoiceStatus computerEvaluateTurn(const GameState *start, const Turn *turn,
                                           ComputerScore *score, GameState *final_state);
ComputerChoiceStatus computerChooseMediumTurn(const GameState *start,
                                               const Turn *turns, size_t turn_count,
                                               Turn *chosen, ComputerScore *chosen_score);
ComputerChoiceStatus computerChooseHardTurn(const GameState *start,
                                             const Turn *turns, size_t turn_count,
                                             Turn *chosen, ComputerScore *chosen_score);

#endif
