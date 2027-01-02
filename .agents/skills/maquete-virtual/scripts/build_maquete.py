"""
Blender Headless (bpy) — Construtor de Maquete Virtual 3D (.glb) Arquitetônica para BringOver CRM.

Gera:
  - Paredes com pintura arquitetônica, rodapés e recortes booleanos limpos
  - Esquadrias em alumínio grafite para janelas, portas-janelas e guarda-corpo de vidro
  - Portas de madeira com batente e maçaneta
  - Pisos diferenciados com tapetes decorativos
  - Mobiliário procedural detalhado (camas com travesseiros/edredom/cabeceira, sofá em L com almofadas,
    painel ripado + TV, mesa de jantar com cadeiras, cozinha com cooktop/cuba/geladeira/ilha,
    mesa redonda + 6 cadeiras na sacada, poltronas, churrasqueira, bancadas e box de banheiro)
  - Painéis panorâmicos de vista real orientados para o interior do imóvel

Execução via Docker:
  docker run --rm -v "${PWD}:/work" -w /work nytimes/blender:latest \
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
        bsdf.inputs["Base Color"].default_value = (0.72, 0.88, 0.96, 1.0)
        bsdf.inputs["Roughness"].default_value = 0.05
        if "Alpha" in bsdf.inputs:
            bsdf.inputs["Alpha"].default_value = 0.22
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
    emit.inputs["Strength"].default_value = 1.05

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
    obj.scale = (max(0.005, size[0]), max(0.005, size[1]), max(0.005, size[2]))
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if material:
        obj.data.materials.append(material)
    return obj


def create_cylinder(name: str, center: tuple, radius: float, depth: float, material, vertices: int = 24):
    bpy.ops.mesh.primitive_cylinder_add(
        vertices=vertices,
        radius=radius,
        depth=depth,
        location=center,
    )
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    return obj


def local_to_world(origin: tuple, rot_rad: float, lx: float, ly: float, lz: float) -> tuple:
    ca, sa = math.cos(rot_rad), math.sin(rot_rad)
    wx = origin[0] + lx * ca - ly * sa
    wy = origin[1] + lx * sa + ly * ca
    wz = origin[2] + lz
    return (wx, wy, wz)


def build_wall_with_openings(wall: dict, idx: int, ceiling_h: float, mats: dict):
    x1, y1 = wall["start"]
    x2, y2 = wall["end"]
    dx, dy = x2 - x1, y2 - y1
    length = math.hypot(dx, dy)
    if length < 0.01:
        return
    angle = math.atan2(dy, dx)
    thickness = float(wall.get("thickness", 0.15))
    height = float(wall.get("height", ceiling_h))
    is_railing = height < 1.5

    wall_mat = mats["railing_curb"] if is_railing else mats.get(wall.get("material", "wall_warm"), mats["wall_warm"])

    cx = (x1 + x2) / 2.0
    cy = (y1 + y2) / 2.0
    wall_obj = create_box(f"Wall_{idx}", (cx, cy, height / 2.0), (length, thickness, height), angle, wall_mat)

    ux, uy = dx / length, dy / length
    openings = wall.get("openings", [])

    # Add baseboard (rodapé) on full-height walls without cutting into openings
    if not is_railing and not openings:
        create_box(
            f"Baseboard_{idx}",
            (cx, cy, 0.05),
            (length, thickness + 0.018, 0.10),
            angle,
            mats["baseboard"],
        )

    for op_i, op in enumerate(openings):
        op_w = float(op["width"])
        op_off = float(op["offset"])
        sill = float(op.get("sillHeight", 0.0))
        head = float(op.get("headHeight", 2.15))
        op_h = max(0.1, head - sill)
        op_type = op.get("type", "door")

        ocx = x1 + ux * (op_off + op_w / 2.0)
        ocy = y1 + uy * (op_off + op_w / 2.0)
        ocz = sill + op_h / 2.0

        cutter = create_box(
            f"Cutter_{idx}_{op_i}",
            (ocx, ocy, ocz),
            (op_w, thickness + 0.10, op_h),
            angle,
            None,
        )
        mod = wall_obj.modifiers.new(name=f"Cut_{op_i}", type="BOOLEAN")
        mod.operation = "DIFFERENCE"
        mod.object = cutter
        bpy.context.view_layer.objects.active = wall_obj
        bpy.ops.object.modifier_apply(modifier=mod.name)
        bpy.data.objects.remove(cutter, do_unlink=True)

        frame_t = 0.045
        if op_type in ("window", "balcony_door"):
            # Transparent glass pane
            create_box(
                f"Glass_{idx}_{op_i}",
                (ocx, ocy, ocz),
                (op_w - 0.04, 0.018, op_h - 0.04),
                angle,
                mats["glass"],
            )
            # Dark aluminum outer frame (top, bottom, left, right)
            frame_mat = mats["frame_dark"]
            # Top rail
            create_box(
                f"FrameTop_{idx}_{op_i}",
                (ocx, ocy, head - frame_t / 2.0),
                (op_w, thickness + 0.02, frame_t),
                angle,
                frame_mat,
            )
            # Bottom rail
            create_box(
                f"FrameBot_{idx}_{op_i}",
                (ocx, ocy, sill + frame_t / 2.0),
                (op_w, thickness + 0.02, frame_t),
                angle,
                frame_mat,
            )
            # Vertical jambs & mullions
            mullions = 4 if op_w >= 4.0 else (3 if op_w >= 2.2 else 2)
            for m in range(mullions):
                frac = m / (mullions - 1)
                mx = x1 + ux * (op_off + frac * op_w)
                my = y1 + uy * (op_off + frac * op_w)
                create_box(
                    f"FramePost_{idx}_{op_i}_{m}",
                    (mx, my, ocz),
                    (frame_t, thickness + 0.02, op_h),
                    angle,
                    frame_mat,
                )
        elif op_type == "door":
            # Wooden door frame (top + 2 sides)
            door_frame_mat = mats["wood_medium"]
            create_box(
                f"DoorTop_{idx}_{op_i}",
                (ocx, ocy, head - 0.025),
                (op_w + 0.06, thickness + 0.025, 0.05),
                angle,
                door_frame_mat,
            )
            for side_idx, dist in enumerate((op_off, op_off + op_w)):
                sx = x1 + ux * dist
                sy = y1 + uy * dist
                create_box(
                    f"DoorJamb_{idx}_{op_i}_{side_idx}",
                    (sx, sy, ocz),
                    (0.045, thickness + 0.025, op_h),
                    angle,
                    door_frame_mat,
                )
            # Slightly open wooden door leaf (35 degrees) so rooms stay visually open
            leaf_w = op_w - 0.06
            hinge_x = x1 + ux * (op_off + 0.03)
            hinge_y = y1 + uy * (op_off + 0.03)
            leaf_angle = angle + math.radians(38.0)
            lx = hinge_x + math.cos(leaf_angle) * (leaf_w / 2.0)
            ly = hinge_y + math.sin(leaf_angle) * (leaf_w / 2.0)
            create_box(
                f"DoorLeaf_{idx}_{op_i}",
                (lx, ly, op_h / 2.0),
                (leaf_w, 0.035, op_h - 0.02),
                leaf_angle,
                mats["wood_light"],
            )


def build_furniture_item(item: dict, idx: int, mats: dict):
    ftype = item.get("type", "box")
    pos = tuple(item["position"])
    sx, sy, sz = item["size"]
    rot = math.radians(float(item.get("rotationDeg", 0.0)))

    def part(suffix: str, lx: float, ly: float, lz: float, w: float, d: float, h: float, mat, extra_rot: float = 0.0):
        wc = local_to_world(pos, rot, lx, ly, lz + h / 2.0)
        return create_box(f"Furn_{idx}_{ftype}_{suffix}", wc, (w, d, h), rot + extra_rot, mat)

    def cyl(suffix: str, lx: float, ly: float, lz: float, radius: float, h: float, mat):
        wc = local_to_world(pos, rot, lx, ly, lz + h / 2.0)
        return create_cylinder(f"Furn_{idx}_{ftype}_{suffix}", wc, radius, h, mat)

    if ftype.startswith("bed"):
        # Rug under bed
        part("rug", 0.15, 0.0, 0.0, sx + 0.7, sy + 0.9, 0.015, mats["rug_cream"])
        # Wooden/upholstered base
        part("base", 0.0, 0.0, 0.0, sx, sy, 0.24, mats["fabric_taupe"])
        # White mattress
        part("mattress", 0.02, 0.0, 0.24, sx - 0.08, sy - 0.08, 0.22, mats["linen_white"])
        # Folded duvet / blanket on foot half of bed
        duvet_mat = mats["fabric_sand"] if "master" in ftype else mats["fabric_sage"]
        part("duvet", sx * 0.20, 0.0, 0.25, sx * 0.56, sy - 0.02, 0.23, duvet_mat)
        # Headboard on -X side
        part("headboard", -sx / 2.0 + 0.04, 0.0, 0.0, 0.08, sy + 0.35, 1.15, mats["wood_warm"])
        # Pillows
        pillow_count = 2 if sy >= 1.5 else 1
        for p in range(pillow_count):
            py = (-sy * 0.24 + p * sy * 0.48) if pillow_count == 2 else 0.0
            part(f"pillow_{p}", -sx / 2.0 + 0.32, py, 0.46, 0.42, min(0.68, sy * 0.42), 0.14, mats["linen_white"])
        # Nightstands beside headboard
        if sy >= 1.5:
            for s_idx, side in enumerate((-1, 1)):
                ny = side * (sy / 2.0 + 0.28)
                part(f"nightstand_{s_idx}", -sx / 2.0 + 0.24, ny, 0.0, 0.42, 0.44, 0.52, mats["wood_light"])
                cyl(f"lamp_{s_idx}", -sx / 2.0 + 0.24, ny, 0.52, 0.11, 0.24, mats["linen_white"])

    elif ftype.startswith("closet"):
        part("body", 0.0, 0.0, 0.0, sx, sy, sz, mats["wood_light"])
        # Subtle vertical door reveals + handles
        doors = max(2, int(round(sy / 0.55)))
        for d in range(doors):
            dy = -sy / 2.0 + (d + 0.5) * (sy / doors)
            part(f"handle_{d}", sx / 2.0 + 0.015, dy, 1.05, 0.02, 0.03, 0.28, mats["metal_dark"])

    elif ftype == "sofa_L":
        # Large woven living rug
        part("rug", 0.1, 0.85, 0.0, sx + 0.8, 2.55, 0.015, mats["rug_beige"])
        # Main sofa base
        part("base", 0.0, 0.0, 0.0, sx, sy, 0.22, mats["fabric_greige"])
        # Backrest (along -Y side)
        part("back", 0.0, -sy / 2.0 + 0.12, 0.22, sx, 0.24, 0.56, mats["fabric_greige"])
        # Left & right armrests
        part("arm_l", -sx / 2.0 + 0.11, 0.0, 0.22, 0.22, sy, 0.36, mats["fabric_greige"])
        part("arm_r", sx / 2.0 - 0.11, 0.0, 0.22, 0.22, sy, 0.36, mats["fabric_greige"])
        # 3 seat cushions
        inner_w = sx - 0.44
        cw = inner_w / 3.0 - 0.02
        for c in range(3):
            cx = -inner_w / 2.0 + (c + 0.5) * (inner_w / 3.0)
            part(f"seat_{c}", cx, 0.08, 0.22, cw, sy - 0.24, 0.18, mats["fabric_cream"])
            part(f"backcush_{c}", cx, -sy / 2.0 + 0.30, 0.40, cw - 0.04, 0.18, 0.34, mats["fabric_cream"])
        # Chaise extension on right (+X, +Y)
        part("chaise_base", sx / 2.0 - 0.48, sy / 2.0 + 0.42, 0.0, 0.96, 0.86, 0.22, mats["fabric_greige"])
        part("chaise_cush", sx / 2.0 - 0.48, sy / 2.0 + 0.42, 0.22, 0.92, 0.84, 0.18, mats["fabric_cream"])
        # Coffee table in front
        part("coffee_table", -0.25, sy / 2.0 + 0.65, 0.0, 1.05, 0.58, 0.34, mats["wood_warm"])

    elif ftype == "tv_panel":
        # Full-height wood slatted accent panel
        part("slat_bg", 0.0, 0.12, 0.0, sx + 0.30, 0.04, 2.55, mats["wood_warm"])
        for s in range(14):
            slx = -(sx + 0.15) / 2.0 + s * ((sx + 0.15) / 13.0)
            part(f"slat_{s}", slx, 0.09, 0.0, 0.045, 0.03, 2.55, mats["wood_medium"])
        # Floating credenza / rack
        part("rack", 0.0, -0.08, 0.22, sx, sy, 0.34, mats["linen_white"])
        # Slim dark TV screen
        part("tv", 0.0, 0.04, 0.95, 1.45, 0.04, 0.82, mats["screen_black"])

    elif ftype == "dining_table":
        # Rug under dining
        part("rug", 0.0, 0.0, 0.0, sx + 1.1, sy + 0.9, 0.015, mats["rug_cream"])
        # Table top + central wood pedestal
        part("top", 0.0, 0.0, sz - 0.05, sx, sy, 0.05, mats["wood_warm"])
        part("pedestal", 0.0, 0.0, 0.0, sx * 0.42, sy * 0.55, sz - 0.05, mats["wood_medium"])
        # 6 chairs (3 on each long side) + 2 head chairs
        for side_i, side in enumerate((-1, 1)):
            for c in range(3):
                cy = -sy * 0.33 + c * (sy * 0.33)
                cx = side * (sx / 2.0 + 0.22)
                part(f"ch_seat_{side_i}_{c}", cx, cy, 0.42, 0.44, 0.44, 0.06, mats["fabric_sand"])
                part(f"ch_back_{side_i}_{c}", cx + side * 0.19, cy, 0.48, 0.06, 0.44, 0.38, mats["wood_warm"])
                part(f"ch_leg_{side_i}_{c}", cx, cy, 0.0, 0.36, 0.36, 0.42, mats["wood_medium"])
        # Green centerpiece vase
        cyl("vase", 0.0, 0.0, sz, 0.12, 0.18, mats["plant_green"])

    elif ftype == "kitchen_counter":
        # Base cabinets
        part("cab", 0.0, 0.0, 0.0, sx, sy, sz - 0.04, mats["wood_light"])
        # Marble countertop
        part("top", 0.0, 0.0, sz - 0.04, sx + 0.02, sy + 0.02, 0.04, mats["marble_white"])
        # Upper cabinets
        part("upper", 0.0, 0.12, 1.55, sx, 0.36, 0.72, mats["linen_white"])
        # Cooktop (black glass on left side)
        part("cooktop", -sx * 0.26, 0.0, sz, 0.65, 0.50, 0.02, mats["screen_black"])
        # Sink basin (stainless steel in center)
        part("sink", 0.10, 0.0, sz - 0.01, 0.55, 0.40, 0.02, mats["metal_stainless"])
        # Refrigerator (stainless steel on right end)
        part("fridge", sx / 2.0 + 0.38, -0.04, 0.0, 0.72, 0.72, 1.92, mats["metal_stainless"])

    elif ftype == "kitchen_island":
        part("base", 0.0, 0.0, 0.0, sx - 0.08, sy - 0.08, sz - 0.05, mats["wood_medium"])
        part("top", 0.0, 0.0, sz - 0.05, sx, sy, 0.05, mats["marble_white"])
        # 3 bar stools on living side (-Y)
        for b in range(3):
            bx = -sx * 0.33 + b * (sx * 0.33)
            cyl(f"stool_seat_{b}", bx, -sy / 2.0 - 0.22, 0.64, 0.17, 0.06, mats["fabric_sand"])
            cyl(f"stool_leg_{b}", bx, -sy / 2.0 - 0.22, 0.0, 0.04, 0.64, mats["metal_dark"])

    elif ftype == "balcony_table":
        # Round gourmet table
        cyl("top", 0.0, 0.0, sz - 0.04, sx * 0.50, 0.04, mats["wood_warm"])
        cyl("base", 0.0, 0.0, 0.0, 0.16, sz - 0.04, mats["metal_dark"])
        cyl("plant", 0.0, 0.0, sz, 0.15, 0.20, mats["plant_green"])
        # 6 chairs around circle
        for c in range(6):
            ang = c * (math.pi / 3.0)
            r = sx * 0.50 + 0.28
            cx, cy = math.cos(ang) * r, math.sin(ang) * r
            part(f"chair_{c}", cx, cy, 0.42, 0.44, 0.44, 0.06, mats["fabric_greige"], ang)
            part(f"chair_leg_{c}", cx, cy, 0.0, 0.34, 0.34, 0.42, mats["metal_dark"], ang)
            bx, by = math.cos(ang) * (r + 0.18), math.sin(ang) * (r + 0.18)
            part(f"chair_back_{c}", bx, by, 0.48, 0.08, 0.44, 0.34, mats["fabric_taupe"], ang)

    elif ftype.startswith("balcony_armchair"):
        part("frame", 0.0, 0.0, 0.0, sx, sy, 0.34, mats["metal_dark"])
        part("seat", 0.0, 0.04, 0.34, sx - 0.08, sy - 0.12, 0.14, mats["fabric_cream"])
        part("back", 0.0, sy / 2.0 - 0.10, 0.42, sx - 0.08, 0.16, 0.36, mats["fabric_cream"])

    elif ftype == "churrasqueira_bancada":
        # Granite counter + sink on left
        part("counter", -sx * 0.22, 0.0, 0.0, sx * 0.55, sy, sz - 0.04, mats["wood_medium"])
        part("top", -sx * 0.22, 0.0, sz - 0.04, sx * 0.56, sy + 0.02, 0.04, mats["granite_dark"])
        part("sink", -sx * 0.30, 0.0, sz, 0.42, 0.36, 0.02, mats["metal_stainless"])
        # Full-height BBQ chimney + dark firebox on right
        part("bbq_tower", sx * 0.28, 0.0, 0.0, sx * 0.42, sy, 2.75, mats["granite_dark"])
        part("bbq_firebox", sx * 0.28, sy / 2.0 - 0.06, 0.88, sx * 0.28, 0.14, 0.55, mats["screen_black"])

    elif ftype.startswith("bathroom"):
        # Vanity + mirror + toilet + shower glass
        part("vanity", -sx * 0.32, 0.0, 0.0, 0.90, 0.46, 0.82, mats["wood_light"])
        part("vanity_top", -sx * 0.32, 0.0, 0.82, 0.92, 0.48, 0.04, mats["marble_white"])
        cyl("toilet", 0.05, 0.0, 0.0, 0.20, 0.42, mats["linen_white"])
        part("shower_glass", sx * 0.26, 0.0, 0.0, 0.03, sy, 2.10, mats["glass"])

    else:
        part("box", 0.0, 0.0, 0.0, sx, sy, sz, mats["wood_light"])


def build_maquete(plan_path: Path, out_glb: Path):
    data = json.loads(plan_path.read_text(encoding="utf-8"))
    base_dir = plan_path.parent
    ceiling_h = float(data.get("ceilingHeight", 2.70))

    clear_scene()

    mats = {
        "wall_warm": make_material("Wall_WarmOffWhite", (0.91, 0.89, 0.85, 1.0), roughness=0.82),
        "wall_accent": make_material("Wall_AccentSand", (0.82, 0.78, 0.72, 1.0), roughness=0.80),
        "railing_curb": make_material("Railing_Curb", (0.86, 0.87, 0.88, 1.0), roughness=0.55),
        "baseboard": make_material("Baseboard_White", (0.96, 0.96, 0.95, 1.0), roughness=0.45),
        "glass": make_glass_material("Window_Glass"),
        "frame_dark": make_material("Aluminum_Graphite", (0.14, 0.16, 0.19, 1.0), roughness=0.35, metallic=0.75),
        "metal_dark": make_material("Metal_Dark", (0.16, 0.17, 0.19, 1.0), roughness=0.40, metallic=0.65),
        "metal_stainless": make_material("Metal_Stainless", (0.72, 0.74, 0.76, 1.0), roughness=0.25, metallic=0.85),
        "screen_black": make_material("Screen_Black", (0.04, 0.05, 0.06, 1.0), roughness=0.15, metallic=0.10),
        "wood_light": make_material("Wood_LightOak", (0.74, 0.62, 0.46, 1.0), roughness=0.50),
        "wood_warm": make_material("Wood_WarmOak", (0.60, 0.44, 0.28, 1.0), roughness=0.48),
        "wood_medium": make_material("Wood_Walnut", (0.42, 0.30, 0.19, 1.0), roughness=0.52),
        "marble_white": make_material("Marble_Calacatta", (0.93, 0.92, 0.90, 1.0), roughness=0.20),
        "granite_dark": make_material("Granite_Dark", (0.18, 0.19, 0.21, 1.0), roughness=0.30),
        "linen_white": make_material("Linen_White", (0.95, 0.94, 0.92, 1.0), roughness=0.88),
        "fabric_cream": make_material("Fabric_Cream", (0.87, 0.84, 0.78, 1.0), roughness=0.90),
        "fabric_greige": make_material("Fabric_Greige", (0.70, 0.67, 0.62, 1.0), roughness=0.88),
        "fabric_taupe": make_material("Fabric_Taupe", (0.54, 0.50, 0.45, 1.0), roughness=0.88),
        "fabric_sand": make_material("Fabric_Sand", (0.76, 0.68, 0.57, 1.0), roughness=0.88),
        "fabric_sage": make_material("Fabric_Sage", (0.56, 0.64, 0.58, 1.0), roughness=0.88),
        "rug_cream": make_material("Rug_Cream", (0.85, 0.82, 0.76, 1.0), roughness=0.95),
        "rug_beige": make_material("Rug_Beige", (0.77, 0.73, 0.66, 1.0), roughness=0.95),
        "plant_green": make_material("Plant_Green", (0.20, 0.42, 0.22, 1.0), roughness=0.75),
    }

    floor_mats = {
        "wood": make_material("Floor_WoodOak", (0.64, 0.49, 0.34, 1.0), roughness=0.42),
        "porcelain": make_material("Floor_PorcelainMarble", (0.90, 0.89, 0.87, 1.0), roughness=0.18),
        "balcony": make_material("Floor_BalconyStone", (0.82, 0.81, 0.78, 1.0), roughness=0.48),
        "wet": make_material("Floor_WetPorcelain", (0.84, 0.86, 0.87, 1.0), roughness=0.24),
    }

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

    # Walls with door/window cutouts, frames, baseboards & doors
    for idx, wall in enumerate(data.get("walls", [])):
        build_wall_with_openings(wall, idx, ceiling_h, mats)

    # Architectural procedural furniture
    for idx, item in enumerate(data.get("furniture", [])):
        build_furniture_item(item, idx, mats)

    # Real view photo backdrops outside windows / balconies
    # Plane normal points toward -Y at rot_z=0 (inward into apartment from +Y north side)
    # At rot_z=-90deg (-pi/2), normal points toward -X (inward into apartment from +X east ocean side)
    for idx, view in enumerate(data.get("views", [])):
        img_rel = view.get("image")
        if not img_rel:
            continue
        img_abs = str((base_dir / img_rel).resolve())
        vx, vy, vz = view["position"]
        vw = float(view.get("width", 18.0))
        vh = float(view.get("height", 10.0))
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

    # Warm architectural lighting exported with scene
    bpy.ops.object.light_add(type="SUN", location=(12.0, -6.0, 12.0), rotation=(math.radians(52), 0.0, math.radians(28)))
    bpy.context.active_object.data.energy = 2.6

    out_glb.parent.mkdir(parents=True, exist_ok=True)
    bpy.ops.export_scene.gltf(
        filepath=str(out_glb),
        export_format="GLB",
        export_apply=True,
        export_lights=True,
    )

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
