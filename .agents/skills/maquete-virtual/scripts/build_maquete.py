"""
Blender Headless (bpy) — Construtor de Maquete Virtual 3D (.glb) para BringOver CRM.

Execução via Docker:
  docker run --rm -v "${PWD}:/work" -w /work nytimes/blender:4.0-cpu \
    blender --background --python .agents/skills/maquete-virtual/scripts/build_maquete.py -- \
    /work/maquetes/<slug>/floorplan.json /work/maquetes/<slug>/output/<slug>.glb
"""
import json
import math
import os
import sys
from pathlib import Path

import bpy


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def make_material(name: str, rgba: tuple, roughness: float = 0.65, metallic: float = 0.0):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs["Base Color"].default_value = rgba
        bsdf.inputs["Roughness"].default_value = roughness
        bsdf.inputs["Metallic"].default_value = metallic
    return mat


def make_glass_material(name: str):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs["Base Color"].default_value = (0.75, 0.88, 0.96, 1.0)
        bsdf.inputs["Roughness"].default_value = 0.08
        if "Alpha" in bsdf.inputs:
            bsdf.inputs["Alpha"].default_value = 0.30
    mat.blend_method = "BLEND"
    return mat


def make_image_backdrop_material(name: str, image_path: str):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()

    out = nodes.new("ShaderNodeOutputMaterial")
    emit = nodes.new("ShaderNodeEmission")
    emit.inputs["Strength"].default_value = 1.0

    tex = nodes.new("ShaderNodeTexImage")
    if os.path.exists(image_path):
        tex.image = bpy.data.images.load(image_path)
        tex.image.pack()
    links.new(tex.outputs["Color"], emit.inputs["Color"])
    links.new(emit.outputs["Emission"], out.inputs["Surface"])
    return mat


def create_box(name: str, center: tuple, size: tuple, rotation_z: float, material):
    bpy.ops.mesh.primitive_cube_add(size=1.0, location=center, rotation=(0.0, 0.0, rotation_z))
    obj = bpy.context.active_object
    obj.name = name
    obj.scale = (size[0], size[1], size[2])
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if material:
        obj.data.materials.append(material)
    return obj


def build_wall_with_openings(wall: dict, idx: int, ceiling_h: float, wall_mat, glass_mat):
    x1, y1 = wall["start"]
    x2, y2 = wall["end"]
    dx, dy = x2 - x1, y2 - y1
    length = math.hypot(dx, dy)
    if length < 0.01:
        return
    angle = math.atan2(dy, dx)
    thickness = float(wall.get("thickness", 0.15))
    height = float(wall.get("height", ceiling_h))

    cx = (x1 + x2) / 2.0
    cy = (y1 + y2) / 2.0
    wall_obj = create_box(f"Wall_{idx}", (cx, cy, height / 2.0), (length, thickness, height), angle, wall_mat)

    ux, uy = dx / length, dy / length
    for op_i, op in enumerate(wall.get("openings", [])):
        op_w = float(op["width"])
        op_off = float(op["offset"])
        sill = float(op.get("sillHeight", 0.0))
        head = float(op.get("headHeight", 2.15))
        op_h = max(0.1, head - sill)

        ocx = x1 + ux * (op_off + op_w / 2.0)
        ocy = y1 + uy * (op_off + op_w / 2.0)
        ocz = sill + op_h / 2.0

        cutter = create_box(
            f"Cutter_{idx}_{op_i}",
            (ocx, ocy, ocz),
            (op_w, thickness + 0.08, op_h),
            angle,
            None,
        )
        mod = wall_obj.modifiers.new(name=f"Cut_{op_i}", type="BOOLEAN")
        mod.operation = "DIFFERENCE"
        mod.object = cutter
        bpy.context.view_layer.objects.active = wall_obj
        bpy.ops.object.modifier_apply(modifier=mod.name)
        bpy.data.objects.remove(cutter, do_unlink=True)

        if op.get("type") in ("window", "balcony_door"):
            create_box(
                f"Glass_{idx}_{op_i}",
                (ocx, ocy, ocz),
                (op_w, 0.02, op_h),
                angle,
                glass_mat,
            )


def build_maquete(plan_path: Path, out_glb: Path):
    data = json.loads(plan_path.read_text(encoding="utf-8"))
    base_dir = plan_path.parent
    ceiling_h = float(data.get("ceilingHeight", 2.70))

    clear_scene()

    wall_mat = make_material("Wall_White", (0.94, 0.94, 0.92, 1.0), roughness=0.8)
    glass_mat = make_glass_material("Window_Glass")
    floor_mats = {
        "wood": make_material("Floor_Wood", (0.68, 0.50, 0.34, 1.0), roughness=0.45),
        "porcelain": make_material("Floor_Porcelain", (0.86, 0.86, 0.84, 1.0), roughness=0.25),
        "balcony": make_material("Floor_Balcony", (0.65, 0.65, 0.63, 1.0), roughness=0.70),
        "wet": make_material("Floor_Wet", (0.78, 0.82, 0.85, 1.0), roughness=0.30),
    }
    furniture_mat = make_material("Furniture_Neutral", (0.45, 0.48, 0.55, 1.0), roughness=0.7)

    # Floors per room
    for i, room in enumerate(data.get("rooms", [])):
        ox, oy = room["origin"]
        rw, rh = room["size"]
        mat = floor_mats.get(room.get("floorMaterial", "porcelain"), floor_mats["porcelain"])
        create_box(
            f"Floor_{i}_{room['name']}",
            (ox + rw / 2.0, oy + rh / 2.0, -0.05),
            (rw, rh, 0.10),
            0.0,
            mat,
        )

    # Walls with door/window cutouts
    for idx, wall in enumerate(data.get("walls", [])):
        build_wall_with_openings(wall, idx, ceiling_h, wall_mat, glass_mat)

    # Scale-reference furniture placeholders
    for idx, item in enumerate(data.get("furniture", [])):
        fx, fy, fz = item["position"]
        sx, sy, sz = item["size"]
        rot = math.radians(float(item.get("rotationDeg", 0.0)))
        create_box(f"Furn_{idx}_{item.get('type', 'box')}", (fx, fy, fz + sz / 2.0), (sx, sy, sz), rot, furniture_mat)

    # Real view photo backdrops outside windows / balconies
    for idx, view in enumerate(data.get("views", [])):
        img_rel = view.get("image")
        if not img_rel:
            continue
        img_abs = str((base_dir / img_rel).resolve())
        vx, vy, vz = view["position"]
        vw = float(view.get("width", 12.0))
        vh = float(view.get("height", 6.0))
        rot_z = math.radians(float(view.get("rotationDeg", 0.0)))

        bpy.ops.mesh.primitive_plane_add(
            size=1.0,
            location=(vx, vy, vz),
            rotation=(math.radians(90.0), 0.0, rot_z),
        )
        plane = bpy.context.active_object
        plane.name = f"ViewBackdrop_{idx}"
        plane.scale = (vw, vh, 1.0)
        bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
        plane.data.materials.append(make_image_backdrop_material(f"ViewMat_{idx}", img_abs))

    # Soft architectural sun light
    bpy.ops.object.light_add(type="SUN", location=(5.0, -5.0, 10.0), rotation=(math.radians(50), 0.0, math.radians(35)))
    bpy.context.active_object.data.energy = 2.5

    out_glb.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.export_scene.gltf(
        filepath=str(out_glb),
        export_format="GLB",
        export_apply=True,
        export_lights=True,
    )

    # Export cameras/hotspots metadata for the Three.js viewer
    cameras_path = out_glb.parent / "cameras.json"
    cameras_payload = {
        "name": data.get("name"),
        "ceilingHeight": ceiling_h,
        "hotspots": data.get("hotspots", []),
    }
    cameras_path.write_text(json.dumps(cameras_payload, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Maquete 3D exportada: {out_glb} ({out_glb.stat().st_size / 1024:.1f} KB)")


def main():
    argv = sys.argv
    if "--" not in argv:
        print("Passe os argumentos após '--': <floorplan.json> <output.glb>")
        sys.exit(1)
    args = argv[argv.index("--") + 1 :]
    if len(args) < 2:
        print("Uso: blender --background --python build_maquete.py -- <floorplan.json> <output.glb>")
        sys.exit(1)
    build_maquete(Path(args[0]), Path(args[1]))


if __name__ == "__main__":
    main()
