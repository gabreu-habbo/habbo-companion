# G-Build design

Compact dark tool window (about 400 px wide) that floats pinned over the Habbo client. It was studied from Raycast and
Linear: graphite surfaces, hairline borders, one accent. The CSS lives in `src/main/resources/gbuild/styles.css`.

## Structure (top to bottom, fixed)

1. Header: avatar head (circle 34), name, room with a status dot. Pin (always on top) and settings on the right.
2. Main tabs (segmented, full width): Build | Presets. Then the screen's sub tabs (underline): Mover · Copiar ·
   Parede / Importar · Exportar. Settings replace both with "Voltar · Configurações".
3. Cards, in workflow order: Seleção (how + Selecionar, Confirmar beside it, Limpar), then Ajustar (arrows, height,
   turn, ghost line). Importar: Preset (list, info, maquete, Escolher local / Lugar original, Colocar direto) and Piso do
   quarto when the preset has one. Exportar: O que salvar (Mobis | Área | Quarto) and Piso do quarto for Quarto.
4. Action bar: Desfazer (with count) on the left, Cancelar and the main action on the right, with its key (⏎).
5. Footer: status line, Registro toggle (log hidden until asked).

## Tokens

| Role | Value |
|---|---|
| Window / body | `#121317` |
| Card | `#17181d`, border `#23252b`, radius 10 |
| Control | `#202228`, border `#2b2e35`, radius 8, height 32 |
| Input | `#0f1013`, border `#2b2e35` |
| Text / strong / muted / faint | `#e9eaee` / `#f2f3f6` / `#8a8f9b` / `#7d818c` |
| Accent (main action) | `#7565f0`, border `#8576ff`, hover `#8273ff` |
| Selected toggle | bg `#221f3a`, border `#5b4fd1`, text `#d6d0ff` |
| Online dot | `#3ccf8e` |
| Danger (Parar) | bg `#3a1d22`, border `#6b2c35` |

Type: Segoe UI 12.5 px body, 13 px tabs, 13.5 px bold name, 12 px card titles (bold, `#aeb2bc`). Code (floor): Consolas 12.

Icons: line icons on a 24 grid (`gbuild.ui.Icons`), 16 px, stroked with the control's text color (`.gb-ico`).

## Rules

- The order on screen is the order of the work; Confirmar sits next to Selecionar.
- One accent only: the main action and what is selected. Everything else is graphite.
- Labels are short verbs or nouns in PT-BR; details go in tooltips.
- The maquete draws each furni's own picture, see-through like the in-game ghost.
