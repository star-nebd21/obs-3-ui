// SPDX-License-Identifier: GPL-2.0-or-later
#include "obs-flutter-vertical.h"
#include "obs-flutter-engine.h"
#include "android-multistream.h"

#include <obs.hpp>
#include <util/platform.h>
#include <algorithm>
#include <fstream>
#include <mutex>

namespace flutter_vertical {
std::string multi_config_path()
{
    return obs_flutter_config_root() + "/android-multistream.json";
}

json load_multi_config()
{
    json cfg = {
        {"targets", json::array()},
        {"vertical", {
            {"server", ""}, {"key", ""}, {"res", 0}, {"bitrate", 3500},
            {"scene", ""}, {"fit", 1}, {"background", ""},
            {"cropX", 0}, {"posX", 0}, {"posY", 0}, {"scale", 100},
            {"blur", 65}, {"backtrackSecs", 30}, {"showBugs", false}, {"scenes", json::array()}, {"links", json::object()}
        }}
    };
    std::ifstream f(multi_config_path());
    if (!f.is_open()) return cfg;
    try {
        json parsed = json::parse(f);
        if (parsed.is_object()) {
            if (parsed.contains("targets") && parsed["targets"].is_array()) {
                cfg["targets"] = parsed["targets"];
            }
            if (parsed.contains("vertical") && parsed["vertical"].is_object()) {
                for (auto it = parsed["vertical"].begin(); it != parsed["vertical"].end(); ++it) {
                    auto &vc = cfg["vertical"];
                    if (vc.contains(it.key()) && vc[it.key()].type() != it.value().type() &&
                        !(vc[it.key()].is_number_integer() && it.value().is_number_integer())) continue;
                    vc[it.key()] = it.value();
                }
            }
        }
    } catch (...) {}
    auto &vc = cfg["vertical"];
    if (!vc["scenes"].is_array()) vc["scenes"] = json::array();
    if (!vc["links"].is_object()) vc["links"] = json::object();
    auto &links = vc["links"];
    for (auto it = links.begin(); it != links.end();)
        if (it.value().is_string()) ++it;
        else it = links.erase(it);
    const int mode = vc.value("fit", 1);
    vc["fit"] = mode == 0 ? 2 : mode >= 1 && mode <= 4 ? mode : 1;
    return cfg;
}

bool save_multi_config(const json &cfg)
{
    std::string path = multi_config_path();
    std::string tmp = path + ".tmp";
    std::ofstream out(tmp, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) return false;
    out << cfg.dump(2);
    out.flush();
    bool ok = out.good();
    out.close();
    if (!ok) return false;
    return rename(tmp.c_str(), path.c_str()) == 0;
}

std::vector<std::string> vertical_layout_choices(const json &config)
{
    std::vector<std::string> choices;
    if (auto *canvas = obs_get_canvas_by_name("OBS Android 9:16")) {
        obs_canvas_enum_scenes(canvas, [](void *data, obs_source_t *source) {
            if (obs_source_is_scene(source))
                static_cast<std::vector<std::string> *>(data)->push_back(obs_source_get_name(source));
            return true;
        }, &choices);
        obs_canvas_release(canvas);
    }
    std::vector<std::string> ordered;
    if (config.contains("scenes") && config["scenes"].is_array()) {
        for (const auto &value : config["scenes"]) {
            if (!value.is_string()) continue;
            const auto name = value.get<std::string>();
            if (std::find(ordered.begin(), ordered.end(), name) != ordered.end()) continue;
            if (std::find(choices.begin(), choices.end(), name) != choices.end()) ordered.push_back(name);
            else if (auto *source = obs_get_source_by_name(name.c_str())) {
                if (obs_source_is_scene(source)) ordered.push_back(name);
                obs_source_release(source);
            }
        }
    }
    for (const auto &name : choices)
        if (std::find(ordered.begin(), ordered.end(), name) == ordered.end()) ordered.push_back(name);
    return ordered;
}

void push_vertical_params_from_cfg(const json &vc)
{
    std::string bg = vc.value("background", "");
    obs_android_vertical_set_background(bg.c_str());
    obs_android_vertical_set_bugs(vc.value("showBugs", false));
    int cropX = vc.value("cropX", 0);
    int posX = vc.value("posX", 0);
    int posY = vc.value("posY", 0);
    int scale = vc.value("scale", 100);
    int blur = vc.value("blur", 65);
    obs_android_vertical_set_transform(cropX, posX, posY, scale, blur);
}

struct VerticalCopyContext {
    obs_scene_t *destination;
    float factor = 1;
    float originX = 0;
    float originY = 0;
};

void CopyVerticalItems(obs_scene_t *original, VerticalCopyContext data)
{
    obs_scene_enum_items(original, [](obs_scene_t *, obs_sceneitem_t *from, void *parameter) {
        auto &context = *static_cast<VerticalCopyContext *>(parameter);
        auto *input = obs_sceneitem_get_source(from);
        obs_sceneitem_t *to = nullptr;
        if (obs_sceneitem_is_group(from)) {
            const std::string groupName = std::string(obs_source_get_name(input)) + " 9:16 " +
                std::to_string(os_gettime_ns());
            to = obs_scene_add_group(context.destination, groupName.c_str());
            if (to) {
                obs_source_copy_filters(obs_sceneitem_get_source(to), input);
                OBSDataAutoRelease before = obs_sceneitem_get_private_settings(from);
                OBSDataAutoRelease after = obs_sceneitem_get_private_settings(to);
                obs_data_set_bool(after, "android_vertical_perspective", obs_data_get_bool(before, "android_vertical_perspective"));
                CopyVerticalItems(obs_sceneitem_group_get_scene(from), {obs_sceneitem_group_get_scene(to)});
            }
        } else {
            // The layout owns its item. Reference the same input so a camera need not open twice.
            to = obs_scene_add(context.destination, input);
        }
        if (!to) return true;
        obs_transform_info info{};
        obs_sceneitem_crop crop{};
        obs_sceneitem_get_info2(from, &info);
        obs_sceneitem_get_crop(from, &crop);
        info.pos.x = (info.pos.x - context.originX) * context.factor;
        info.pos.y = (info.pos.y - context.originY) * context.factor;
        if (info.bounds_type == OBS_BOUNDS_NONE) {
            info.scale.x *= context.factor;
            info.scale.y *= context.factor;
        } else {
            info.bounds.x *= context.factor;
            info.bounds.y *= context.factor;
        }
        obs_sceneitem_set_info2(to, &info);
        obs_sceneitem_set_crop(to, &crop);
        obs_sceneitem_set_scale_filter(to, obs_sceneitem_get_scale_filter(from));
        obs_sceneitem_set_blending_method(to, obs_sceneitem_get_blending_method(from));
        obs_sceneitem_set_blending_mode(to, obs_sceneitem_get_blending_mode(from));
        obs_sceneitem_set_visible(to, obs_sceneitem_visible(from));
        obs_sceneitem_set_locked(to, obs_sceneitem_locked(from));
        return true;
    }, &data);
}

void CopyIntoVerticalLayout(obs_scene_t *from, obs_scene_t *to)
{
    auto *source = obs_scene_get_source(from);
    const float width = obs_source_get_width(source);
    const float height = obs_source_get_height(source);
    if (width <= 0 || height <= 0) return;
    const float factor = std::max(720 / width, 1280 / height);
    CopyVerticalItems(from, {to, factor, (width - 720 / factor) * .5f, (height - 1280 / factor) * .5f});
    obs_source_copy_filters(obs_scene_get_source(to), source);
}

obs_source_t *find_layout(const std::string &name, bool legacy)
{
    if (name.empty()) return nullptr;
    OBSCanvasAutoRelease canvas = obs_get_canvas_by_name("OBS Android 9:16");
    auto *source = canvas ? obs_canvas_get_source_by_name(canvas, name.c_str()) : nullptr;
    if (!source && legacy) source = obs_get_source_by_name(name.c_str());
    if (source && (!obs_source_is_scene(source) || obs_source_removed(source))) {
        obs_source_release(source);
        return nullptr;
    }
    return source;
}

// __UNLINKED__ holds the previous layout. A collection change clears that choice.
static std::mutex lastMutex;
static std::string lastScene;

static std::string exchange_target(const json &vc, bool update, std::string *previous = nullptr)
{
    const int fit = vc.value("fit", 1);
    const auto program = obs_flutter_active_scene();
    auto name = fit == 4 ? vc["links"].value(program, "") : fit == 1 ? vc.value("scene", "") : "";
    std::lock_guard<std::mutex> lock(lastMutex);
    if (previous) *previous = lastScene;
    if (name == "__UNLINKED__") name = lastScene;
    if (name == "__FOLLOW__") name.clear();
    if (!name.empty()) {
        const auto names = vertical_layout_choices(vc);
        if (std::find(names.begin(), names.end(), name) == names.end()) name.clear();
    }
    if (update) lastScene = name;
    return name;
}

std::string resolve_scene(const json &vc)
{
    return exchange_target(vc, false);
}

json state(const json &vc)
{
    json result = vc;
    result["configured"] = !vc.value("server", "").empty();
    if (!obs_initialized()) return result;
    const auto choices = vertical_layout_choices(vc);
    result["sceneChoices"] = choices;
    result["independent"] = json::array();
    for (const auto &name : choices) {
        OBSSourceAutoRelease src = find_layout(name);
        if (src) result["independent"].push_back(name);
    }
    result["program"] = obs_flutter_active_scene();
    result["resolved"] = resolve_scene(vc);
    if (vc.value("fit", 1) != 1 || result["resolved"] == "") result["scene"] = "";
    result["mainScenes"] = json::array();
    obs_enum_scenes([](void *data, obs_source_t *src) {
        if (obs_source_is_scene(src)) static_cast<json *>(data)->push_back(obs_source_get_name(src));
        return true;
    }, &result["mainScenes"]);
    char stats[1024]{};
    if (obs_android_vertical_get_stats(stats, sizeof(stats))) {
        auto data = json::parse(stats, nullptr, false);
        if (data.is_object()) result["stats"] = data;
    }
    return result;
}

// Match Qt: attach the filter to a local group so shared cameras remain untouched.
json perspective(const json &req)
{
    OBSSourceAutoRelease source = find_layout(req.value("verticalScene", ""));
    auto *scene = source ? obs_scene_from_source(source) : nullptr;
    auto *item = scene ? obs_scene_find_sceneitem_by_id(scene, req.value("id", int64_t(-1))) : nullptr;
    if (!item || obs_sceneitem_locked(item)) return {{"ok", false}};
    OBSDataAutoRelease metadata = obs_sceneitem_get_private_settings(item);
    const bool wrapped = obs_sceneitem_is_group(item) && obs_data_get_bool(metadata, "android_vertical_perspective");
    auto *holder = wrapped ? obs_sceneitem_get_source(item) : nullptr;
    OBSSourceAutoRelease filter = holder ? obs_source_get_filter_by_name(holder, "Perspectiva 3D") : nullptr;
    OBSDataAutoRelease values = filter ? obs_source_get_settings(filter) : obs_data_create();
    if (!req.contains("enabled")) {
        return {{"ok", true}, {"enabled", !filter || obs_source_enabled(filter)},
                {"pitch", obs_data_get_double(values, "pitch")}, {"yaw", obs_data_get_double(values, "yaw")},
                {"roll", obs_data_get_double(values, "roll")}, {"zoom", filter ? obs_data_get_double(values, "zoom") : 100}};
    }
    const bool enabled = req.value("enabled", true);
    if (!filter && !enabled) return {{"ok", true}};
    for (const auto *key : {"pitch", "yaw", "roll", "zoom"})
        obs_data_set_double(values, key, req.value(key, 0.0));
    if (!filter) {
        filter = obs_source_create_private("android_perspective_filter", "Perspectiva 3D", values);
        if (!filter) return {{"ok", false}, {"error", "Perspective filter is unavailable."}};
        if (!holder) {
            const auto name = std::string("3D · ") + obs_source_get_name(obs_sceneitem_get_source(item));
            auto *group = obs_scene_insert_group2(scene, name.c_str(), &item, 1, true);
            if (!group) return {{"ok", false}};
            item = group;
            OBSDataAutoRelease groupData = obs_sceneitem_get_private_settings(item);
            obs_data_set_bool(groupData, "android_vertical_perspective", true);
            holder = obs_sceneitem_get_source(item);
        }
        obs_source_filter_add(holder, filter);
    } else obs_source_update(filter, values);
    obs_source_set_enabled(filter, enabled);
    return {{"ok", obs_flutter_save_collection_merged()}, {"id", obs_sceneitem_get_id(item)}};
}

json details(const std::string &name)
{
    OBSSourceAutoRelease source = find_layout(name);
    if (!source) return {{"ok", false}, {"error", "The vertical scene is no longer in this collection."}};
    OBSDataArrayAutoRelease items = obs_data_array_create();
    obs_flutter_collect_scene_items(obs_scene_from_source(source), items);
    OBSDataAutoRelease data = obs_data_create();
    obs_data_set_array(data, "sources", items);
    auto out = json::parse(obs_data_get_json(data));
    out["ok"] = true;
    out["inputs"] = json::array();
    obs_enum_sources([](void *param, obs_source_t *s) {
        if (!obs_source_is_scene(s) && !obs_source_is_group(s) && (obs_source_get_output_flags(s) & OBS_SOURCE_VIDEO))
            static_cast<json *>(param)->push_back(obs_source_get_name(s));
        return true;
    }, &out["inputs"]);
    return out;
}

void update_main_link(const std::string &oldName, const std::string &newName)
{
    auto cfg = load_multi_config();
    auto &links = cfg["vertical"]["links"];
    if (!links.contains(oldName)) return;
    if (!newName.empty()) links[newName] = links[oldName];
    links.erase(oldName);
    if (save_multi_config(cfg)) obs_flutter_sync_vertical(false);
}

static void set_mode(json &vc, int mode, const std::string &scene = {})
{
    vc["fit"] = mode;
    vc["scene"] = scene;
    vc["autoLinks"] = mode == 4;
}

bool configure(json &cfg, const json &req, std::string &error)
{
    auto fail = [&](const char *msg) { error = msg; return false; };
    auto &vc = cfg["vertical"];
    auto &links = vc["links"];
    const auto action = req.value("action", "");
    const auto scene = req.value("scene", "");
    auto names = vertical_layout_choices(vc);
    auto current = std::find(names.begin(), names.end(), scene);
    if (!scene.empty() && current == names.end()) return fail("The vertical scene is no longer in this collection.");
    bool changedCollection = false;
    if (action == "save_vertical") {
        for (auto field : {"server", "key", "background"})
            if (req.contains(field) && req[field].is_string()) vc[field] = req[field];
        if (req.contains("showBugs")) vc["showBugs"] = req.value("showBugs", false);
        auto number = [&](const char *field, int lo, int hi) {
            if (req.contains(field)) vc[field] = std::clamp(req.value(field, lo), lo, hi);
        };
        number("bitrate", 500, 15000);
        number("res", 0, 1);
        number("cropX", -100, 100);
        number("posX", -100, 100);
        number("posY", -100, 100);
        number("scale", 25, 180);
        number("blur", 15, 100);
        number("backtrackSecs", 15, 120);
        if (!scene.empty()) set_mode(vc, 1, scene);
        else if (req.contains("fit") || req.contains("scene")) set_mode(vc, std::clamp(req.value("fit", 1), 1, 4));
    } else if (action == "layout_link") {
        const auto main = req.value("main", "");
        OBSSourceAutoRelease src = obs_get_source_by_name(main.c_str());
        if (!src || !obs_source_is_scene(src)) return fail("The landscape scene was not found.");
        links[main] = !scene.empty() ? scene : req.value("hold", false) ? "__UNLINKED__" : "__FOLLOW__";
        set_mode(vc, 4);
    } else {
        auto name = req.value("name", "");
        if (action == "layout_create" || action == "layout_rename") {
            if (name.rfind("[V] ", 0) != 0) name = "[V] " + name;
            if (name.size() <= 4) return fail("Enter a name for the scene.");
            OBSSourceAutoRelease existing = find_layout(name);
            OBSSourceAutoRelease main = obs_get_source_by_name(name.c_str());
            if (existing || main) return fail("A scene or source with that name already exists.");
        }
        if (action == "layout_create") {
            const bool program = req.value("program", false);
            OBSSourceAutoRelease from = program ? obs_get_source_by_name(obs_flutter_active_scene().c_str())
                                                : find_layout(scene, true);
            if ((program || !scene.empty()) && (!from || !obs_source_is_scene(from)))
                return fail("The scene to copy was not found.");
            OBSCanvasAutoRelease canvas = obs_flutter_ensure_vertical_canvas();
            if (!canvas) return fail("Could not create the 9:16 canvas.");
            OBSSceneAutoRelease layout = obs_canvas_scene_create(canvas, name.c_str());
            if (!layout) return fail("Could not create the 9:16 scene.");
            auto *source = obs_scene_get_source(layout);
            OBSDataAutoRelease settings = obs_source_get_settings(source);
            obs_data_set_bool(settings, "custom_size", true);
            obs_data_set_int(settings, "cx", 720);
            obs_data_set_int(settings, "cy", 1280);
            obs_source_load2(source);
            if (from) CopyIntoVerticalLayout(obs_scene_from_source(from), layout);
            names.push_back(name);
            changedCollection = true;
        } else if (action == "layout_move" && current != names.end()) {
            if (req.value("up", true)) {
                if (current != names.begin()) std::iter_swap(current, current - 1);
            } else if (current + 1 != names.end()) std::iter_swap(current, current + 1);
        } else if ((action == "layout_rename" || action == "layout_delete") && current != names.end()) {
            OBSSourceAutoRelease src = find_layout(scene);
            if (!src)             return fail("Duplicate this legacy scene before editing it.");
            if (action == "layout_delete") {
                name.clear();
                obs_source_remove(src);
                names.erase(current);
            } else {
                obs_source_set_name(src, name.c_str());
                *current = name;
            }
            if (vc.value("scene", "") == scene) vc["scene"] = name;
            for (auto &value : links)
                if (value == scene) value = name.empty() ? "__FOLLOW__" : name;
            std::lock_guard<std::mutex> lock(lastMutex);
            if (lastScene == scene) lastScene = name;
            changedCollection = true;
        } else return fail("Vertical operation unavailable.");
        vc["scenes"] = names;
    }
    if (changedCollection && !obs_flutter_save_collection_merged()) return fail("Could not save the collection.");
    if (!save_multi_config(cfg)) return fail("Could not save the vertical configuration.");
    obs_flutter_sync_vertical(false);
    return true;
}
} // namespace flutter_vertical

obs_source_t *obs_flutter_vertical_preview(const std::string &name)
{
    using namespace flutter_vertical;
    if (!name.empty()) return find_layout(name);
    const auto cfg = load_multi_config();
    const auto &vc = cfg["vertical"];
    auto target = resolve_scene(vc);
    if (!target.empty()) return find_layout(target, true);
    push_vertical_params_from_cfg(vc);
    return obs_android_vertical_preview_create(vc.value("fit", 1), vc.value("background", "").c_str());
}

void obs_flutter_sync_vertical(bool reset, obs_source_t *transition, int duration)
{
    using namespace flutter_vertical;
    if (reset) {
        std::lock_guard<std::mutex> lock(lastMutex);
        lastScene.clear();
    }
    const auto cfg = load_multi_config();
    const auto &vc = cfg["vertical"];
    std::string previous;
    const auto target = exchange_target(vc, true, &previous);
    const int fit = vc.value("fit", 1);
    if (!transition) push_vertical_params_from_cfg(vc);
    if (transition && previous == target) return;
    if (transition && fit == 4 && !previous.empty() && !target.empty() &&
        (obs_android_multistream_active_count() > 0 || obs_android_vertical_is_recording() ||
         obs_android_vertical_is_backtrack_active())) {
        OBSSourceAutoRelease from = find_layout(previous, true);
        OBSSourceAutoRelease to = find_layout(target, true);
        OBSDataAutoRelease settings = obs_source_get_settings(transition);
        OBSSourceAutoRelease portrait = obs_source_create_private(obs_source_get_id(transition), "Vertical transition", settings);
        if (portrait && from && to) {
            obs_transition_set_size(portrait, 720, 1280);
            obs_transition_set_scale_type(portrait, OBS_TRANSITION_SCALE_ASPECT);
            obs_transition_set_alignment(portrait, OBS_ALIGN_CENTER);
            obs_transition_set(portrait, from);
            if (obs_transition_start(portrait, OBS_TRANSITION_MODE_AUTO, duration, to)) {
                obs_android_vertical_set_transition(target.c_str(), portrait);
                return;
            }
        }
    }
    obs_android_vertical_set_scene(target.c_str(), fit);
}
