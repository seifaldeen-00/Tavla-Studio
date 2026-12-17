#ifndef THEMES_H
#define THEMES_H

#include "raylib.h"

typedef enum {
    THEME_ROYAL_WALNUT,
    THEME_MIDNIGHT_EMERALD,
    THEME_OTTOMAN_HERITAGE,
    THEME_CYBER_TAVLA,
    THEME_SCANDINAVIAN
} ThemeId;

typedef struct {
    Color background;
    Color frame;
    Color panel;
    Color field;
    Color point_light;
    Color point_dark;
    Color white_checker;
    Color black_checker;
    Color accent;
} Theme;

const Theme *themesGet(ThemeId id);
const char *themesName(ThemeId id);

#endif
