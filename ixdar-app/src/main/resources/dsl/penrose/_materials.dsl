def inkTone(name: STRING, tone: FLOAT) -> MATERIAL:
    finish = set_material(name=name, base_color=<tone, tone, tone>, glsl="penrose_ink.glsl")
    return(material=finish.material)
end

def oakFinish() -> MATERIAL:
    return(material=inkTone(name="oak", tone=0.055).material)
end

def honeyFinish() -> MATERIAL:
    return(material=inkTone(name="honey", tone=0.115).material)
end

def goldFinish() -> MATERIAL:
    return(material=inkTone(name="gold", tone=0.77).material)
end

def strawFinish() -> MATERIAL:
    return(material=inkTone(name="straw", tone=0.298).material)
end

def ironFinish() -> MATERIAL:
    return(material=inkTone(name="iron", tone=0.3).material)
end

def foamFinish() -> MATERIAL:
    return(material=inkTone(name="foam", tone=0.98).material)
end

def surfFinish() -> MATERIAL:
    return(material=inkTone(name="surf", tone=0.79).material)
end

def inkFinish() -> MATERIAL:
    return(material=inkTone(name="ink", tone=0.004).material)
end

def peachFinish() -> MATERIAL:
    return(material=inkTone(name="peach", tone=0.74).material)
end

def redFinish() -> MATERIAL:
    return(material=inkTone(name="red", tone=0.1).material)
end

def blueFinish() -> MATERIAL:
    return(material=inkTone(name="blue", tone=0.036).material)
end

def roseFinish() -> MATERIAL:
    return(material=inkTone(name="rose", tone=0.42).material)
end

def wallFinish() -> MATERIAL:
    return(material=inkTone(name="wall", tone=0.455).material)
end

def shadeFinish() -> MATERIAL:
    return(material=inkTone(name="shade", tone=0.19).material)
end

def trimFinish() -> MATERIAL:
    return(material=inkTone(name="trim", tone=0.695).material)
end

def slateFinish() -> MATERIAL:
    return(material=inkTone(name="slate", tone=0.045).material)
end

def tileFinish() -> MATERIAL:
    return(material=inkTone(name="tile", tone=0.34).material)
end

def nightFinish() -> MATERIAL:
    return(material=inkTone(name="night", tone=0.012).material)
end

def sandFinish() -> MATERIAL:
    return(material=inkTone(name="sand", tone=0.65).material)
end
