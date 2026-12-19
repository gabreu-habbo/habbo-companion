package gbuild.ghost;

import furnidata.FurniDataTools;
import furnidata.details.FloorItemDetails;

/** Width/length of a floor furni type in tiles ({xdim, ydim} from furnidata); {1,1} when unknown. */
public interface FurniSizes {

    int[] dims(int typeId);

    static FurniSizes ones() { return t -> new int[]{1, 1}; }

    static FurniSizes of(FurniDataTools tools) {
        return t -> {
            if (tools == null || !tools.isReady()) return new int[]{1, 1};
            String name = tools.getFloorItemName(t);
            FloorItemDetails d = name == null ? null : tools.getFloorItemDetails(name);
            return d == null ? new int[]{1, 1} : new int[]{Math.max(1, d.xDim), Math.max(1, d.yDim)};
        };
    }
}
