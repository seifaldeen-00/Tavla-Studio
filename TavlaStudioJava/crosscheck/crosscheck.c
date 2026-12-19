/* Reads positions written by CrossCheck.java and prints the C engine's
   reachable end positions and Medium/Hard choices in the same format. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "game.h"
#include "rules.h"
#include "computer.h"

#define CAP 20000
static Turn turns[CAP];
static char keys[CAP][160];

static void key(const GameState *g, char *out) {
    int n = 0;
    for (int i = 0; i < 24; i++) n += sprintf(out + n, "%d,", g->board[i]);
    sprintf(out + n, "%d,%d,%d,%d", g->bar[0], g->bar[1], g->borne_off[0], g->borne_off[1]);
}
static void endKey(const GameState *s, const Turn *t, char *out) {
    GameState e = *s;
    for (int i = 0; i < t->count; i++) if (!rulesApplyMove(&e, &t->moves[i])) { strcpy(out, "ILLEGAL"); return; }
    key(&e, out);
}
static int cmp(const void *a, const void *b) { return strcmp((const char *)a, (const char *)b); }

int main(int argc, char **argv) {
    FILE *f = fopen(argv[1], "r");
    GameState g;
    int idx = 0;
    while (1) {
        memset(&g, 0, sizeof g);
        int v[34];
        for (int i = 0; i < 34; i++) if (fscanf(f, "%d", &v[i]) != 1) return 0;
        for (int i = 0; i < 24; i++) g.board[i] = v[i];
        g.bar[0] = v[24]; g.bar[1] = v[25]; g.borne_off[0] = v[26]; g.borne_off[1] = v[27];
        g.side = v[28]; g.dice_count = v[29];
        for (int i = 0; i < 4; i++) { g.dice[i] = v[30 + i]; g.die_used[i] = false; }
        g.phase = GAME_MOVE; g.opening_roll = false; g.turn_moves = 0;
        size_t n = 0;
        RulesTurnStatus st = rulesGenerateTurns(&g, turns, CAP, &n);
        if (st == RULES_TURNS_CAPACITY_EXCEEDED || st == RULES_TURNS_INVALID_INPUT) { printf("#%d STATUS %d\n", idx++, st); continue; }
        if (st == RULES_TURNS_NO_MOVES) n = 0;
        for (size_t i = 0; i < n; i++) endKey(&g, &turns[i], keys[i]);
        qsort(keys, n, sizeof keys[0], cmp);
        size_t unique = 0;
        for (size_t i = 0; i < n; i++) if (i == 0 || strcmp(keys[i], keys[i - 1]) != 0) memmove(keys[unique++], keys[i], sizeof keys[0]);
        printf("#%d ends=%zu\n", idx++, unique);
        for (size_t i = 0; i < unique; i++) printf("  %s\n", keys[i]);
        Turn chosen; ComputerScore sc; char k[160];
        if (n > 0 && computerChooseMediumTurn(&g, turns, n, &chosen, &sc) == COMPUTER_CHOICE_OK) { endKey(&g, &chosen, k); printf("  medium %s\n", k); }
        else printf("  medium none\n");
        if (n > 0 && computerChooseHardTurn(&g, turns, n, &chosen, &sc) == COMPUTER_CHOICE_OK) { endKey(&g, &chosen, k); printf("  hard %s\n", k); }
        else printf("  hard none\n");
    }
}
