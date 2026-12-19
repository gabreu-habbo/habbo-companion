# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

(Not a browser: a JavaFX desktop window, a G-Earth extension for Windows. Built as JavaFX nodes plus one CSS file; the
JavaFX CSS dialect is the styling surface.)

## Users

The author and a small group of builder friends who make rooms and wired setups in Habbo Hotel. They use G-Build while
playing, with the window pinned on top of the game client, covering part of the room.

## Product Purpose

G-Build joins two community tools (G-BuildTools and G-Presets) into one extension: select furni in the game, move or
copy them through a ghost that only the user sees, move wall items, and export/import presets (blueprints of furni with
their configured wireds). Success: building and copying wired setups quickly and safely, without leaving the game.

## Positioning

The ghost: every move, copy and preset import is previewed in the room itself before anything real is sent, and every
action can be undone one step at a time (up to 10).

## Operating Context

- Window floats pinned over the Habbo client; the game stays visible and keeps priority.
- Work happens in game clicks (selecting furni, clicking floor squares) and window buttons, back and forth.
- Flow per task, top to bottom: choose what (Selecionar / Área / Quarto inteiro) → Confirmar (ghost appears) → adjust
  (arrows, height, turn) → Alocar / Colocar cópia / Colocar preset; Desfazer afterwards.
- Logs exist for testing but stay hidden unless opened.

## Capabilities and Constraints

- Screens: Build → Mover, Copiar, Parede; Presets → Importar, Exportar; Configurações.
- Keyboard shortcuts must keep working: NumPad arrows, + / − height, Enter = main action, Ctrl+Z = undo.
- All UI text in Portuguese (PT-BR). Code and commits in English.
- Compact window (about 400 px wide), only what is needed is shown.
- Safety: one action per click, safe pacing of packets; nothing automated beyond what the user clicked.
- Corner profile shows the connected character's head (Habbo avatar imaging), name and current room.

## Brand Commitments

- Name: G-Build. No Habbo logos or official art.

## Evidence on Hand

- No screenshots, testimonials or users beyond the author and friends. Nothing to fabricate.

## Product Principles

1. The game comes first: the window is small, calm, and never fights the room for attention.
2. The order on screen is the order of the work.
3. Preview before acting; every real action is undoable.
4. Show only what the current step needs; details on demand.
