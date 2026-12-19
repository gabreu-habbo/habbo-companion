package extension.tools.importutils;

/** Follows an import started from code: progress per stage, then one report at the end. */
public interface ImportListener {
    /** Stages: "Colocando", "Configurando wireds", "Movendo". */
    void progress(String stage, int done, int total);

    void finished(ImportReport report);

    /** One line for the log: which furni is being placed, set up or moved, and what went wrong with it. */
    default void detail(String line) {}
}
