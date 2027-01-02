# Shared materials (DSL-174): one def per material, each a set_material on the faces of `geometry`
# picked by `label` (label_region, ring_regions label, label_geometry) and `selection`, so every part made of
# the same stuff shares one shader and export_mesh writes it as one glTF PBR material. Colours are
# linear RGB; feature sizes are in metres, for models built at life size. The `glsl` file is what the
# mesh viewer draws; the noise numbers beside it are what a GLB holds until an export bakes the GLSL.
#   from lib.materials import *
#   armour = steel_blackened(geometry=breastplate.geometry, label="breastplate")
#   figure = skin(geometry=armour.geometry, label="body")

# Blackened plate steel, the II.140 armour: near-black metal, a fairly tight highlight broken by
# overlapping hammer dents and patchy roughness, never an even plastic sheen.
def steel_blackened(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="steel_blackened", base_color=<0.08, 0.08, 0.09>, metallic=1.0, roughness=0.36, feature_size=0.012, bump=0.0004, roughness_noise=0.8, color_noise=0.5, anisotropy=0.15, seed=11, glsl="lib/glsl/steel_blackened.glsl")
    return(geometry=shaded.geometry)
end

# Brass or gilt fittings: warm yellow metal, a little worn.
def brass(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="brass", base_color=<0.72, 0.5, 0.18>, metallic=1.0, roughness=0.28, feature_size=0.003, bump=0.00005, roughness_noise=0.5, color_noise=0.15, seed=12, glsl="lib/glsl/brass.glsl")
    return(geometry=shaded.geometry)
end

# Oiled oak: brown dielectric with grain-sized colour and roughness variation.
def wood(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="wood", base_color=<0.21, 0.12, 0.056>, roughness=0.6, feature_size=0.006, bump=0.0002, roughness_noise=0.3, color_noise=0.35, seed=13, glsl="lib/glsl/wood.glsl")
    return(geometry=shaded.geometry)
end

# Skin: warm, soft, light scattered beneath the surface, fine pore relief.
def skin(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="skin", base_color=<0.55, 0.36, 0.27>, roughness=0.5, feature_size=0.002, bump=0.00003, roughness_noise=0.2, color_noise=0.08, subsurface=0.3, seed=14, glsl="lib/glsl/skin.glsl")
    return(geometry=shaded.geometry)
end

# Dark brown hair: stranded, so its highlight stretches along the strands.
def hair(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="hair", base_color=<0.065, 0.037, 0.022>, roughness=0.6, feature_size=0.002, bump=0.0001, color_noise=0.3, anisotropy=0.8, seed=15, glsl="lib/glsl/hair.glsl")
    return(geometry=shaded.geometry)
end

# Weathered grey stone: matte, rough relief, mottled colour.
def stone(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="stone", base_color=<0.4, 0.38, 0.34>, roughness=0.85, feature_size=0.02, bump=0.002, roughness_noise=0.1, color_noise=0.3, seed=16, glsl="lib/glsl/stone.glsl")
    return(geometry=shaded.geometry)
end

# Clear glass: smooth, fully transmitting, index 1.5.
def glass(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="glass", base_color=<0.95, 0.97, 0.96>, roughness=0.02, transmission=1.0, ior=1.5, seed=17)
    return(geometry=shaded.geometry)
end

# Still river water: dark green-blue, glossy, transmitting, index 1.33, small ripples.
def water(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="water", base_color=<0.1, 0.2, 0.24>, roughness=0.08, feature_size=0.05, bump=0.002, transmission=0.6, ior=1.33, seed=18, glsl="lib/glsl/water.glsl")
    return(geometry=shaded.geometry)
end

# Summer grass: matte green with patchy colour.
def grass(geometry: GEOMETRY_BUNDLE, label: STRING = "", selection: BOOLEAN = true) -> GEOMETRY_BUNDLE:
    shaded = set_material(geometry=geometry, label=label, selection=selection, name="grass", base_color=<0.11, 0.25, 0.055>, roughness=0.9, feature_size=0.03, bump=0.003, roughness_noise=0.1, color_noise=0.4, seed=19, glsl="lib/glsl/grass.glsl")
    return(geometry=shaded.geometry)
end
