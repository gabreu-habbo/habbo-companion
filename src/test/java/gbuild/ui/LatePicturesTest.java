package gbuild.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LatePicturesTest {

    @Test
    void aPictureThatArrivesLaterIsFilledInOnce() {
        Map<String, String> loaded = new HashMap<>();
        LatePictures<String> late = new LatePictures<>(loaded::get);
        List<String> shown = new ArrayList<>();

        late.show("sandbag", shown::add);
        assertEquals(List.of(), shown);

        loaded.put("sandbag", "pic");
        late.arrived();
        late.arrived();
        assertEquals(List.of("pic"), shown);
    }

    @Test
    void aKnownPictureIsShownAtOnceAndForgottenRowsAreDropped() {
        Map<String, String> loaded = new HashMap<>(Map.of("chair", "c"));
        LatePictures<String> late = new LatePictures<>(loaded::get);
        List<String> shown = new ArrayList<>();

        late.show("chair", shown::add);
        late.show("table", shown::add);
        late.clear();
        loaded.put("table", "t");
        late.arrived();
        assertEquals(List.of("c"), shown);
    }
}
