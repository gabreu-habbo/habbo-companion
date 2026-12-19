package extension.tools.presetconfig;

import extension.tools.postconfig.FurniPostConfig;
import extension.tools.postconfig.PostConfig;
import extension.tools.presetconfig.ads_bg.PresetAdsBackground;
import extension.tools.presetconfig.binding.PresetWiredFurniBinding;
import extension.tools.presetconfig.furni.PresetFurni;
import extension.tools.presetconfig.recolorable.PresetRecolorable;
import extension.tools.presetconfig.wired.PresetWireds;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class PresetConfig implements PresetJsonConfigurable {

    private List<PresetFurni> furniture;
    private PresetWireds presetWireds;
    private List<PresetWiredFurniBinding> bindings;
    private List<PresetAdsBackground> adsBackgrounds;
    private List<PresetRecolorable> recolorables;
    /** Preset furni id -> the real furni id it was exported from (in memory only, never in the file). */
    private Map<Integer, Integer> sourceIds = new HashMap<>();
    private gearth.extensions.parsers.HPoint origin = null;
    /** The room's floor code (whole-room presets): pasted in Habbo's floor editor before importing. */
    private String floorPlan = null;
    private java.util.Set<Integer> externalIds = new java.util.HashSet<>();

    public PresetConfig(List<PresetFurni> furniture, PresetWireds presetWireds, List<PresetWiredFurniBinding> bindings, List<PresetAdsBackground> adsBackgrounds, List<PresetRecolorable> recolorables) {
        this.furniture = furniture;
        this.presetWireds = presetWireds;
        this.bindings = bindings;
        this.adsBackgrounds = adsBackgrounds;
        this.recolorables = recolorables;
    }

    public PresetConfig(JSONObject object) {
        furniture = object.getJSONArray("furni").toList().stream()
                .map(o -> new PresetFurni(new JSONObject((Map)o))).collect(Collectors.toList());

        presetWireds = new PresetWireds(object.getJSONObject("wired"));

        bindings = object.getJSONArray("bindings").toList().stream()
                .map(o -> new PresetWiredFurniBinding(new JSONObject((Map)o))).collect(Collectors.toList());

        adsBackgrounds = !object.has("adsBackgrounds") ? new ArrayList<>() :
                object.getJSONArray("adsBackgrounds").toList().stream()
                .map(o -> new PresetAdsBackground(new JSONObject((Map)o))).collect(Collectors.toList());

        if (object.has("floorPlan")) floorPlan = object.getString("floorPlan");
        if (object.has("origin")) {
            JSONObject o = object.getJSONObject("origin");
            origin = new gearth.extensions.parsers.HPoint(o.getInt("x"), o.getInt("y"));
        }

        recolorables = !object.has("recolorables") ? new ArrayList<>() :
                object.getJSONArray("recolorables").toList().stream()
                .map(o -> new PresetRecolorable(new JSONObject((Map)o))).collect(Collectors.toList());
    }

    @Override
    public JSONObject toJsonObject() {
        JSONObject object = new JSONObject();

        JSONArray jsonFurni = new JSONArray(furniture.stream().map(PresetFurni::toJsonObject).collect(Collectors.toList()));
        JSONArray jsonBindings = new JSONArray(bindings.stream().map(PresetWiredFurniBinding::toJsonObject).collect(Collectors.toList()));

        object.put("furni", jsonFurni);
        object.put("wired", presetWireds.toJsonObject());
        object.put("bindings", jsonBindings);
        if (!adsBackgrounds.isEmpty()) {
            object.put("adsBackgrounds", adsBackgrounds);
        }
        if (!recolorables.isEmpty()) {
            object.put("recolorables", recolorables);
        }
        if (floorPlan != null) object.put("floorPlan", floorPlan);
        if (origin != null) object.put("origin", new JSONObject().put("x", origin.getX()).put("y", origin.getY()));
        return object;
    }


    public Map<Integer, Integer> applyPostConfig(PostConfig postConfig) {
        Map<Integer, Integer> furniIdMap = new HashMap<>();
        // maps placeholder furni id in the config to the real furni in the room
        // this must be created here because postconfig may already replace preset furni with real furni

        // apply global classname mapper
        // apply useExistingFurni
        for (int i = furniture.size() - 1; i >= 0 ; i--) {
            PresetFurni p = furniture.get(i);
            FurniPostConfig c = postConfig.getFurniPostConfig(p.getFurniName());
//            furniIdMap.put(p.getFurniId(), -1);
            if (c != null && c.isUseExistingFurni()) {
                furniIdMap.put(p.getFurniId(), c.getExistingFurniId());
                furniture.remove(i);
            }
            else if (postConfig.getClassMapping(p.getClassName()) != null) {
                p.setClassName(postConfig.getClassMapping(p.getClassName()));
            }
        }
        // todo apply other stuff

        return furniIdMap;
    }

    public List<PresetFurni> getFurniture() {
        return furniture;
    }

    public void setFurniture(List<PresetFurni> furniture) {
        this.furniture = furniture;
    }

    public PresetWireds getPresetWireds() {
        return presetWireds;
    }

    public void setPresetWireds(PresetWireds presetWireds) {
        this.presetWireds = presetWireds;
    }

    public List<PresetWiredFurniBinding> getBindings() {
        return bindings;
    }

    public void setBindings(List<PresetWiredFurniBinding> bindings) {
        this.bindings = bindings;
    }

    public List<PresetAdsBackground> getAdsBackgrounds() {
        return adsBackgrounds;
    }

    public void setAdsBackgrounds(List<PresetAdsBackground> adsBackgrounds) {
        this.adsBackgrounds = adsBackgrounds;
    }

    /** Real ids of room furni outside the export that wireds still point at (memory only, not in the JSON). */
    public java.util.Set<Integer> getExternalIds() {
        return externalIds;
    }

    public void setExternalIds(java.util.Set<Integer> ids) {
        this.externalIds = new java.util.HashSet<>(ids);
    }

    /** The preset's corner in the room it came from (G-Build exports), or null (G-Presets files). */
    public gearth.extensions.parsers.HPoint getOrigin() { return origin; }

    public String getFloorPlan() { return floorPlan; }

    public void setFloorPlan(String floorPlan) { this.floorPlan = floorPlan; }

    public void setOrigin(gearth.extensions.parsers.HPoint origin) { this.origin = origin; }

    public Map<Integer, Integer> getSourceIds() {
        return sourceIds;
    }

    public void setSourceIds(Map<Integer, Integer> sourceIds) {
        this.sourceIds = new HashMap<>(sourceIds);
    }

    public List<PresetRecolorable> getRecolorables() {
        return recolorables;
    }

    public void setRecolorables(List<PresetRecolorable> recolorables) {
        this.recolorables = recolorables;
    }
}
