# Anatomical landmarks on DSL-70's neutral adult head, in metres.
# Tip, bridge, upper lip pin, chin, jaw pair, cheek pair, brow pair, orbital pins.
# Each preset supplies displacements in this same order. The neck stays fixed.
def facial_identity(source: GEOMETRY_BUNDLE, deltas: STRING, amount: FLOAT = 1.0) -> GEOMETRY_BUNDLE:
    shaped = deform_handles(geometry=source, handles="0,1.643,0.128; 0,1.672,0.111; 0,1.617,0.111; 0,1.581,0.109; -0.051,1.6,0.045; 0.051,1.6,0.045; -0.047,1.651,0.081; 0.047,1.651,0.081; -0.031,1.692,0.1; 0.031,1.692,0.1; -0.032,1.672,0.09; 0.032,1.672,0.09", offsets=deltas, radius=0.065, strength=amount)
    return(mesh=shaped.geometry)
end

def angular_face(source: GEOMETRY_BUNDLE, amount: FLOAT = 1.0) -> GEOMETRY_BUNDLE:
    shaped = facial_identity(source=source, amount=amount, deltas="0,-0.002,0.006; 0,0,0.003; 0,0,0; 0,-0.005,0.003; 0.005,0,0; -0.005,0,0; -0.003,0.003,0.002; 0.003,0.003,0.002; 0,0,0.003; 0,0,0.003; 0,0,0; 0,0,0")
    return(mesh=shaped.mesh)
end

def broad_face(source: GEOMETRY_BUNDLE, amount: FLOAT = 1.0) -> GEOMETRY_BUNDLE:
    shaped = facial_identity(source=source, amount=amount, deltas="0,0.002,-0.003; 0,0,-0.002; 0,0,0; 0,0.002,-0.002; -0.007,0,0.002; 0.007,0,0.002; -0.004,-0.002,0.005; 0.004,-0.002,0.005; 0,-0.002,0; 0,-0.002,0; 0,0,0; 0,0,0")
    return(mesh=shaped.mesh)
end
