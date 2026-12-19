from lib.hair import *
from lib.charles5 import *

# One source bust in groom coordinates (Y up, +Z forward).
head = load_mesh(path="${IXDAR_DATA_ROOT}/ixdar-exports/charles5.glb")
groom = charles_groom(head=head.geometry)


