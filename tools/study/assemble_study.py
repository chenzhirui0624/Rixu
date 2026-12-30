"""Rebuild embedded lessons. Run from a scratch directory with a report/ subdirectory."""
from forge import *
import importlib
def assemble(path,selection=None):
    b=Bank()
    for module in (selection or ['quantity','tables','reason','figures','politics','commons','diction','prose','writing','lingua']):
        print('Building',module,flush=True)
        importlib.import_module(module).build(b)
    b.emit(Path(path))
if __name__=='__main__':assemble(*[sys.argv[1],sys.argv[2:]])

