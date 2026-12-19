package gbuild.assets;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FurniLookTest {

    static final String SANDBAG_ASSETS = """
            <assets>
              <asset name="bag_64_a_4_0" x="26" y="19"/>
              <asset name="bag_icon_a" x="13" y="10"/>
              <asset name="bag_64_a_2_0" flipH="1" source="bag_64_a_4_0" x="26" y="19"/>
              <asset name="bag_64_sd_4_0" x="20" y="5"/>
            </assets>""";
    static final String SANDBAG_VIS = """
            <visualizationData type="bag"><graphics>
              <visualization size="32" layerCount="1" angle="45"><directions><direction id="4"/></directions></visualization>
              <visualization size="64" layerCount="1" angle="45">
                <layers/>
                <directions><direction id="4"/><direction id="2"/></directions>
                <colors/>
              </visualization>
            </graphics></visualizationData>""";

    static FurniLook sandbag() {
        return FurniLook.of("bag", SANDBAG_ASSETS, SANDBAG_VIS, Map.of("bag_64_a_4_0", new int[]{50, 31}, "bag_64_sd_4_0", new int[]{40, 20}));
    }

    @Test
    void ownDirectionKeepsItsOffset() {
        List<FurniLook.Part> p = sandbag().parts(4, 0);
        assertEquals(1, p.size(), "the shadow is left out");
        assertEquals(new FurniLook.Part("bag_64_a_4_0", -26, -19, false, 1.0, false, -1), p.get(0));
    }

    @Test
    void mirroredDirectionFlipsAroundTheAnchor() {
        FurniLook.Part p = sandbag().parts(2, 0).get(0);
        assertEquals("bag_64_a_4_0", p.image());
        assertTrue(p.flip());
        assertEquals(26 - 50, p.dx());
        assertEquals(-19, p.dy());
    }

    @Test
    void missingDirectionUsesOneItHas() {
        assertEquals("bag_64_a_4_0", sandbag().parts(6, 0).get(0).image());
        assertEquals("bag_64_a_4_0", sandbag().parts(0, 0).get(0).image());
    }

    @Test
    void layersAreDrawnFromLowestZAndKeepAlphaInkAndColor() {
        String assets = """
                <assets>
                  <asset name="f_64_a_0_0" x="64" y="17"/>
                  <asset name="f_64_b_0_0" x="64" y="17"/>
                  <asset name="f_64_c_0_0" x="10" y="10"/>
                </assets>""";
        String vis = """
                <visualizationData type="f"><graphics>
                  <visualization size="64" layerCount="3" angle="90">
                    <layers>
                      <layer id="0" z="-10000"/>
                      <layer id="1" z="-20000" alpha="128"/>
                      <layer id="2" ink="ADD"/>
                    </layers>
                    <directions><direction id="0"/></directions>
                    <colors><color id="3"><colorLayer id="0" color="FF8000"/></color></colors>
                  </visualization>
                </graphics></visualizationData>""";
        FurniLook f = FurniLook.of("f", assets, vis, Map.of("f_64_a_0_0", new int[]{128, 66}, "f_64_b_0_0", new int[]{128, 33},
                "f_64_c_0_0", new int[]{20, 20}));
        List<FurniLook.Part> p = f.parts(0, 3);
        assertEquals(List.of("f_64_b_0_0", "f_64_a_0_0", "f_64_c_0_0"), p.stream().map(FurniLook.Part::image).toList());
        assertEquals(128 / 255.0, p.get(0).alpha(), 1e-9);
        assertEquals(0xFF8000, p.get(1).tint());
        assertTrue(p.get(2).add());
        assertEquals(-1, f.parts(0, 0).get(1).tint(), "no color asked: no tint");
        assertFalse(f.underlay(0), "layer c has z 0");
        assertFalse(sandbag().underlay(4));
    }

    @Test
    void floorsLieUnderTheRest() {
        String vis = """
                <visualizationData type="f"><graphics>
                  <visualization size="64" layerCount="1" angle="90">
                    <layers><layer id="0" z="-10000"/></layers>
                    <directions><direction id="0"/></directions>
                  </visualization>
                </graphics></visualizationData>""";
        FurniLook f = FurniLook.of("f", "<assets><asset name=\"f_64_a_0_0\" x=\"64\" y=\"17\"/></assets>", vis,
                Map.of("f_64_a_0_0", new int[]{128, 66}));
        assertTrue(f.underlay(0));
    }

    @Test
    void directionCanMoveALayer() {
        String assets = """
                <assets>
                  <asset name="t_64_a_2_0" x="0" y="0"/>
                  <asset name="t_64_b_2_0" x="0" y="0"/>
                </assets>""";
        String vis = """
                <visualizationData type="t"><graphics>
                  <visualization size="64" layerCount="2" angle="90">
                    <layers><layer id="0" z="5"/><layer id="1" z="1"/></layers>
                    <directions><direction id="2"><layer id="1" z="9"/></direction></directions>
                  </visualization>
                </graphics></visualizationData>""";
        FurniLook f = FurniLook.of("t", assets, vis, Map.of("t_64_a_2_0", new int[]{1, 1}, "t_64_b_2_0", new int[]{1, 1}));
        assertEquals(List.of("t_64_a_2_0", "t_64_b_2_0"), f.parts(2, 0).stream().map(FurniLook.Part::image).toList());
    }
}
