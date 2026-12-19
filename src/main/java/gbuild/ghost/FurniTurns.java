package gbuild.ghost;

import java.util.Set;

/**
 * The direction a furni really takes when a turn asks for {@code wanted}: furni are drawn in only some of the 8
 * directions (many in 2, some in 1), and the game shows another one for the rest.
 */
public interface FurniTurns {

    int turn(int typeId, int wanted);

    static FurniTurns any() { return (t, d) -> Math.floorMod(d, 8); }

    /**
     * {@code wanted} if the furni has it; else the opposite one (2↔6, 0↔4: same tiles, same look for symmetric
     * furni); else the nearest it has. No known directions: {@code wanted}.
     */
    static int pick(Set<Integer> valid, int wanted) {
        int w = Math.floorMod(wanted, 8);
        if (valid == null || valid.isEmpty() || valid.contains(w)) return w;
        int opposite = (w + 4) % 8;
        if (valid.contains(opposite)) return opposite;
        int best = w, dist = 9;
        for (int v : valid) {
            int d = Math.min(Math.floorMod(v - w, 8), Math.floorMod(w - v, 8));
            if (d < dist || (d == dist && v < best)) { best = v; dist = d; }
        }
        return best;
    }
}
