package gbuild.room;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoomModelFloorCodeTest {

    @Test
    void codeIsTheMapRows() {
        RoomModel r = new RoomModel();
        assertEquals("", r.floorCode());
        r.setFloorPlan("x00\r000\r");
        assertEquals("x00\n000", r.floorCode());
    }
}
