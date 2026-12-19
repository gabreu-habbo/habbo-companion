package gbuild;

import gbuild.ghost.GhostController;
import gbuild.selection.Selection;
import gbuild.selection.SelectionHighlighter;

/** What G-Build draws in the room (ghost, white outline): taken away when the window closes, back when it opens. */
public class ScreenEffects {

    private final GhostController ghost;
    private final SelectionHighlighter look;
    private final Selection selection;
    private final Runnable cancelPick;

    /** @param cancelPick disarms a pending "Escolher lajota" so it cannot swallow a click in game later */
    public ScreenEffects(GhostController ghost, SelectionHighlighter look, Selection selection, Runnable cancelPick) {
        this.ghost = ghost;
        this.look = look;
        this.selection = selection;
        this.cancelPick = cancelPick;
    }

    /** "Limpar seleção": the ghost goes too (nothing is moved on the server). */
    public void clearSelection() {
        ghost.cancel();
        selection.clear();
    }

    public void removeAll() {
        cancelPick.run();
        ghost.clear();
        look.setEnabled(false);
    }

    public void restore() {
        look.setEnabled(true);
    }
}
