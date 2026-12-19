package extension.tools.importutils;

import game.FloorState;
import gearth.extensions.parsers.HPoint;

import java.util.*;

public class StackTileUtils {

    public static StackTileInfo findBestDropLocation(int x, int y, List<StackTileInfo> potentialStacktiles, FloorState floorState) {
        return findBestDropLocation(x, y, potentialStacktiles, floorState, null);
    }

    /**
     * For a furni covering {@code w} x {@code h} squares from (x, y): a spot where a stack tile lies under all of them,
     * so the whole furni takes the tile's height (a square left off the tile would lift it onto whatever stands
     * there). When no tile is big enough, as above (the tile under (x, y) only).
     */
    public static StackTileInfo findBestDropLocation(int x, int y, int w, int h, List<StackTileInfo> potentialStacktiles, FloorState floorState, HPoint avoid) {
        if (!floorState.inRoom()) return null;
        if (w > 1 || h > 1) {
            potentialStacktiles.sort((o1, o2) -> -Integer.compare(o1.getDimension(), o2.getDimension()));
            for (StackTileInfo info : potentialStacktiles) {
                int d = info.getDimension();
                if (d >= w && d >= h) {
                    HPoint at = coveringSpot(x, y, w, h, d, floorState, avoid);
                    if (at != null) return new StackTileInfo(info.getFurniId(), at, 0, d);
                }
                else if (d == -1 && w * h == 2) {
                    int rotation = w == 2 ? 0 : 2;
                    int tw = w == 2 ? 2 : 1, th = w == 2 ? 1 : 2;
                    if (flat(x, y, tw, th, floorState) && !covers(new HPoint(x, y), tw, th, avoid))
                        return new StackTileInfo(info.getFurniId(), new HPoint(x, y), rotation, -1);
                }
            }
        }
        return findBestDropLocation(x, y, potentialStacktiles, floorState, avoid);
    }

    /** The corner nearest (x, y) of a d x d tile that lies under the whole w x h furni, or null. */
    private static HPoint coveringSpot(int x, int y, int w, int h, int d, FloorState floorState, HPoint avoid) {
        List<HPoint> spots = new ArrayList<>();
        for (int x2 = x; x2 >= Math.max(x + w - d, 0); x2--)
            for (int y2 = y; y2 >= Math.max(y + h - d, 0); y2--) spots.add(new HPoint(x2, y2));
        spots.sort(Comparator.comparingInt(p -> (x - p.getX()) * (x - p.getX()) + (y - p.getY()) * (y - p.getY())));
        for (HPoint p : spots)
            if (flat(p.getX(), p.getY(), d, d, floorState) && !covers(p, d, d, avoid)) return p;
        return null;
    }

    private static boolean flat(int x, int y, int w, int h, FloorState floorState) {
        char ref = floorState.floorHeight(x, y);
        if (ref == 'x') return false;
        for (int dx = 0; dx < w; dx++)
            for (int dy = 0; dy < h; dy++)
                if (floorState.floorHeight(x + dx, y + dy) != ref) return false;
        return true;
    }

    /** As above, but a stack tile never covers {@code avoid} (the importer's reserved spot). */
    public static StackTileInfo findBestDropLocation(int x, int y, List<StackTileInfo> potentialStacktiles, FloorState floorState, HPoint avoid) {
        if (!floorState.inRoom()) return null;

        potentialStacktiles.sort((o1, o2) -> -Integer.compare(o1.getDimension(), o2.getDimension()));

        for (StackTileInfo info : potentialStacktiles) {
            int dimension = info.getDimension();
            if (dimension != -1) {
                HPoint dropLocation = findBestDropLocation(x, y, dimension, floorState, avoid);

                if (dropLocation != null) {
                    return new StackTileInfo(info.getFurniId(), dropLocation, 0, dimension);
                }
            }
            else {
                // is 1x2 tile
                char rootChar = floorState.floorHeight(x, y);
                if (rootChar == 'x') continue;

                HPoint location = null;
                int rotation = -1;

                if (floorState.floorHeight(x+1, y) == rootChar) {
                    location = new HPoint(x, y);
                    rotation = 0;
                }
                else if (floorState.floorHeight(x, y+1) == rootChar) {
                    location = new HPoint(x, y);
                    rotation = 2;
                }
                else if (floorState.floorHeight(x-1, y) == rootChar) {
                    location = new HPoint(x-1, y);
                    rotation = 0;
                }
                else if (floorState.floorHeight(x, y-1) == rootChar) {
                    location = new HPoint(x, y-1);
                    rotation = 2;
                }

                // fix: never put the stack tile on the reserved spot
                if (location != null && covers(location, rotation == 0 ? 2 : 1, rotation == 0 ? 1 : 2, avoid)) location = null;
                if (location != null) {
                    return new StackTileInfo(info.getFurniId(), location, rotation, -1);
                }
            }
        }

        return null;
    }

    private static boolean covers(HPoint at, int w, int h, HPoint p) {
        return p != null && p.getX() >= at.getX() && p.getX() < at.getX() + w && p.getY() >= at.getY() && p.getY() < at.getY() + h;
    }

    public static HPoint findBestDropLocation(int x, int y, int stackDimensions, FloorState floorState) {
        return findBestDropLocation(x, y, stackDimensions, floorState, null);
    }

    public static HPoint findBestDropLocation(int x, int y, int stackDimensions, FloorState floorState, HPoint avoid) {
        List<HPoint> possibleLocations = new ArrayList<>();

        for (int x2 = x; x2 > Math.max(x - stackDimensions, 0); x2--) {
            for (int y2 = y; y2 > Math.max(y - stackDimensions, 0); y2--) {
                possibleLocations.add(new HPoint(x2, y2));
            }
        }

        possibleLocations.sort((o1, o2) -> {
            int score1 = (x-o1.getX())*(x-o1.getX()) + (y-o1.getY())*(y-o1.getY());
            int score2 = (x-o2.getX())*(x-o2.getX()) + (y-o2.getY())*(y-o2.getY());

            return score1 - score2;
        });

        outerloop:
        for (HPoint p : possibleLocations) {
            int x2 = p.getX();
            int y2 = p.getY();
            char referenceChar = floorState.floorHeight(x2, y2);
            if (referenceChar == 'x') continue;
            if (covers(p, stackDimensions, stackDimensions, avoid)) continue;

            for (int x3 = 0; x3 < stackDimensions; x3++) {
                for (int y3 = 0; y3 < stackDimensions; y3++) {
                    if (floorState.floorHeight(x2 + x3, y2 + y3) != referenceChar) continue outerloop;
                }
            }

            return new HPoint(x2, y2);
        }

        return null;
    }

}
