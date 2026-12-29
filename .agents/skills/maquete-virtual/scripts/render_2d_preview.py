#!/usr/bin/env python3
"""
Gera um SVG 2D limpo a partir de floorplan.json para validação visual de medidas,
paredes, portas, janelas, cômodos e posição das vistas antes de gerar o 3D no Blender.
"""
import json
import math
import sys
from pathlib import Path


def render_svg(data: dict) -> str:
    walls = data.get("walls", [])
    rooms = data.get("rooms", [])
    hotspots = data.get("hotspots", [])
    views = data.get("views", [])

    xs, ys = [], []
    for w in walls:
        xs.extend([w["start"][0], w["end"][0]])
        ys.extend([w["start"][1], w["end"][1]])
    if not xs:
        xs, ys = [0, 10], [0, 10]

    min_x, max_x = min(xs) - 1.5, max(xs) + 1.5
    min_y, max_y = min(ys) - 1.5, max(ys) + 1.5
    scale = 80.0
    width = (max_x - min_x) * scale
    height = (max_y - min_y) * scale

    def tx(x: float) -> float:
        return (x - min_x) * scale

    def ty(y: float) -> float:
        return (max_y - y) * scale

    room_colors = {
        "wood": "#fef3c7",
        "porcelain": "#f1f5f9",
        "balcony": "#dcfce7",
        "wet": "#e0f2fe",
    }

    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width:.1f} {height:.1f}" '
        f'style="background:#ffffff;font-family:sans-serif">',
        f'<text x="16" y="28" font-size="18" font-weight="bold" fill="#0f172a">'
        f'{data.get("name", "Planta Baixa")} — Pé direito: {data.get("ceilingHeight", 2.7)}m</text>',
    ]

    # Rooms
    for room in rooms:
        x0, y0 = room["origin"]
        rw, rh = room["size"]
        fill = room_colors.get(room.get("floorMaterial", "porcelain"), "#f8fafc")
        parts.append(
            f'<rect x="{tx(x0):.1f}" y="{ty(y0 + rh):.1f}" width="{rw * scale:.1f}" '
            f'height="{rh * scale:.1f}" fill="{fill}" stroke="#cbd5e1" stroke-width="1" />'
        )
        cx, cy = tx(x0 + rw / 2), ty(y0 + rh / 2)
        parts.append(
            f'<text x="{cx:.1f}" y="{cy:.1f}" text-anchor="middle" font-size="12" '
            f'font-weight="600" fill="#334155">{room["name"]}</text>'
        )
        parts.append(
            f'<text x="{cx:.1f}" y="{cy + 14:.1f}" text-anchor="middle" font-size="10" '
            f'fill="#64748b">{rw:.2f}m × {rh:.2f}m</text>'
        )

    # Walls & openings
    for wall in walls:
        x1, y1 = wall["start"]
        x2, y2 = wall["end"]
        thickness = wall.get("thickness", 0.15) * scale
        parts.append(
            f'<line x1="{tx(x1):.1f}" y1="{ty(y1):.1f}" x2="{tx(x2):.1f}" y2="{ty(y2):.1f}" '
            f'stroke="#0f172a" stroke-width="{max(thickness, 4):.1f}" stroke-linecap="square" />'
        )
        length = math.hypot(x2 - x1, y2 - y1)
        if length > 0:
            ux, uy = (x2 - x1) / length, (y2 - y1) / length
            for op in wall.get("openings", []):
                o0 = op["offset"]
                o1 = o0 + op["width"]
                ox1, oy1 = x1 + ux * o0, y1 + uy * o0
                ox2, oy2 = x1 + ux * o1, y1 + uy * o1
                color = "#2563eb" if "window" in op.get("type", "") or "balcony" in op.get("type", "") else "#d97706"
                parts.append(
                    f'<line x1="{tx(ox1):.1f}" y1="{ty(oy1):.1f}" x2="{tx(ox2):.1f}" y2="{ty(oy2):.1f}" '
                    f'stroke="{color}" stroke-width="{max(thickness - 2, 3):.1f}" />'
                )

    # Views
    for v in views:
        vx, vy = v["position"][0], v["position"][1]
        parts.append(
            f'<circle cx="{tx(vx):.1f}" cy="{ty(vy):.1f}" r="8" fill="#16a34a" />'
            f'<text x="{tx(vx):.1f}" y="{ty(vy) - 12:.1f}" text-anchor="middle" font-size="11" '
            f'font-weight="700" fill="#15803d">Vista: {v.get("label", "Foto")}</text>'
        )

    # Camera hotspots
    for hs in hotspots:
        hx, hy = hs["position"][0], hs["position"][1]
        parts.append(
            f'<circle cx="{tx(hx):.1f}" cy="{ty(hy):.1f}" r="6" fill="#2563eb" stroke="#ffffff" stroke-width="2" />'
        )

    parts.append("</svg>")
    return "\n".join(parts)


def main() -> None:
    if len(sys.argv) < 3:
        print("Uso: python render_2d_preview.py <floorplan.json> <preview-2d.svg>")
        sys.exit(1)
    src = Path(sys.argv[1])
    dst = Path(sys.argv[2])
    data = json.loads(src.read_text(encoding="utf-8"))
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(render_svg(data), encoding="utf-8")
    print(f"Preview 2D gerado em: {dst}")


if __name__ == "__main__":
    main()
