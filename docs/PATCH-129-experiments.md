# PATCH-129 experiment tables

[Read the handover first](PATCH-129-handover.md). These are historical measurements at different revisions and stages. Keep controls within each block. Filenames identify evidence under the original worktree's ignored `tmp/` directory. The data here travel with this file. Dashes or blank fields indicate missing measurements. A stopped run is not a zero.

## Field and crease controls

From `coverage/*.tsv`. Each row gives the variant file stem, model, outcome, cones, patches, quads, crease edge count, and shares pinned, traced, on an arc, on the layout and on quads. Failure text is abbreviated. The header-only whole runs A and A+1 recorded no result.

```text
A bolt_in_tri ok 24 55 12437 106 0.991 0.000 0.172 0.250 0.389
A hand_in_tri ok 42 480 15362 5 0.834 0.000 0.385 0.000 0.515
A fandisk_in_tri ok 32 182 16489 680 0.980 0.000 0.284 0.019 0.272
A elk_in_tri ok 78 572 15584 17 0.890 0.000 0.185 0.056 0.199
A botijo_in_tri ok 74 665 12635 13 0.758 0.000 0.268 0.111 0.111
A feline_in_tri ok 118 1618 10014 20 1.000 0.000 0.163 0.291 0.399
A largest_creases ok 26 113 21022 379 0.759 0.000 0.459 0.052 0.414
A+1+2-whole repaired ok 146 5296 25755 744 1.000 1.000 0.998 0.963 0.967
A+1+2 bolt_in_tri ok 24 98 11692 106 1.000 1.000 1.000 1.000 1.000
A+1+2 hand_in_tri ok 42 850 10887 5 1.000 1.000 1.000 1.000 1.000
A+1+2 fandisk_in_tri ok 32 1106 16871 680 1.000 1.000 0.920 0.898 0.915
A+1+2 elk_in_tri ok 78 934 13068 17 1.000 1.000 1.000 0.954 0.954
A+1+2 botijo_in_tri ok 74 1037 15827 13 1.000 1.000 1.000 1.000 1.000
A+1+2 feline_in_tri ok 118 2303 11918 20 1.000 1.000 1.000 1.000 1.000
A+1+2 largest_creases ok 26 420 18825 379 1.000 1.000 1.000 0.982 0.988
A+1+3-whole repaired ok 146 400 22501 744 1.000 0.532 0.665 0.198 0.483
A+1+3 bolt_in_tri ok 24 55 10504 106 1.000 0.623 0.623 0.035 0.229
A+1+3 hand_in_tri ok 42 497 13841 5 1.000 0.204 0.249 0.000 0.486
A+1+3 fandisk_in_tri ok 32 148 13582 680 1.000 0.950 0.801 0.108 0.249
A+1+3 elk_in_tri ok 78 572 15365 17 1.000 0.000 0.338 0.168 0.345
A+1+3 botijo_in_tri ok 74 698 15177 13 1.000 0.000 0.184 0.000 0.000
A+1+3 feline_in_tri ok 118 1559 9074 20 1.000 0.147 0.319 0.071 0.095
A+1+3 largest_creases ok 26 83 20243 379 1.000 0.590 0.619 0.002 0.364
A+2-whole repaired ok 146 5643 25717 744 0.783 0.783 0.943 0.811 0.872
A+2 bolt_in_tri ok 24 104 12616 106 0.991 0.991 1.000 0.991 0.991
A+2 hand_in_tri ok 42 789 15050 5 0.834 0.834 0.834 0.875 0.875
A+2 fandisk_in_tri ok 32 2202 12655 680 0.980 0.980 0.946 0.931 0.934
A+2 elk_in_tri ok 78 1007 13800 17 0.890 0.890 0.890 0.905 0.905
A+2 botijo_in_tri ok 74 963 14804 13 0.758 0.758 0.905 0.776 0.776
A+2 feline_in_tri ok 118 2303 11918 20 1.000 1.000 1.000 1.000 1.000
A+2 largest_creases ok 26 447 14763 379 0.759 0.759 0.978 0.716 0.782
A+2+3-whole repaired ok 146 3373 19137 744 0.775 0.775 0.893 0.716 0.878
A+2+3 bolt_in_tri ok 24 78 12104 106 0.991 0.991 0.972 0.957 0.962
A+2+3 hand_in_tri ok 42 762 13526 5 0.834 0.834 0.834 0.875 0.875
A+2+3 fandisk_in_tri ok 32 786 17016 680 0.975 0.975 0.944 0.934 0.936
A+2+3 elk_in_tri ok 78 1007 13800 17 0.890 0.890 0.890 0.905 0.905
A+2+3 botijo_in_tri ok 74 963 14804 13 0.758 0.758 0.905 0.776 0.776
A+2+3 feline_in_tri ok 118 2253 11508 20 1.000 1.000 1.000 1.000 1.000
A+2+3 largest_creases ok 26 340 12658 379 0.759 0.759 0.861 0.732 0.748
A1 bolt_in_tri ok 24 55 11913 106 1.000 0.000 0.161 0.153 0.340
A1 hand_in_tri ok 42 480 15430 5 1.000 0.000 0.249 0.000 0.474
A1 fandisk_in_tri ok 32 241 13995 680 1.000 0.000 0.285 0.045 0.256
A1 elk_in_tri ok 78 572 15365 17 1.000 0.000 0.338 0.168 0.345
A1 botijo_in_tri ok 74 698 15177 13 1.000 0.000 0.184 0.000 0.000
A1 feline_in_tri ok 118 1618 10014 20 1.000 0.000 0.163 0.291 0.399
A1 largest_creases ok 26 113 21868 379 1.000 0.000 0.418 0.007 0.403
A12-first bolt_in_tri ok 24 98 11838 106 1.000 1.000 0.991 0.153 0.361
A12-first hand_in_tri ok 42 1130 14280 5 1.000 1.000 1.000 0.348 0.674
A12-first fandisk_in_tri FAILED java.lang.IllegalStateException: patch 79 side 1 carries 2 arcs; the resolution is only well defined once every side is one arc, so a
A12-first elk_in_tri FAILED java.lang.IllegalStateException: patch 225 side 1 carries 2 arcs; the resolution is only well defined once every side is one arc, so a de
A12-first botijo_in_tri FAILED java.lang.IllegalStateException: patch 84 side 0 carries 2 arcs; the resolution is only well defined once every side is one arc, so a
A12-first feline_in_tri FAILED java.lang.IllegalStateException: patch 173 side 0 carries 2 arcs; the resolution is only well defined once every side is one arc, so a
A12-first largest_creases ok 26 659 19487 379 1.000 1.000 0.999 0.320 0.448
A12 bolt_in_tri ok 24 98 11692 106 1.000 1.000 1.000 0.092 0.255
A12 hand_in_tri ok 42 850 10887 5 1.000 1.000 1.000 0.551 0.776
A12 fandisk_in_tri ok 32 1106 16871 680 1.000 1.000 0.908 0.222 0.393
A12 elk_in_tri ok 78 934 13068 17 1.000 1.000 0.898 0.472 0.472
A12 botijo_in_tri ok 74 1037 15827 13 1.000 1.000 1.000 0.201 0.346
A12 feline_in_tri ok 118 2303 11918 20 1.000 1.000 0.969 0.859 0.890
A12 largest_creases ok 26 420 19233 379 1.000 1.000 0.995 0.119 0.379
A123h-before-contract-rule bolt_in_tri ok 24 70 11802 106 1.000 1.000 0.865 0.828 0.856
A123h-before-contract-rule hand_in_tri ok 42 829 10730 5 1.000 1.000 1.000 1.000 1.000
A123h-before-contract-rule fandisk_in_tri ok 32 368 12402 680 1.000 1.000 0.918 0.903 0.913
A123h-before-contract-rule elk_in_tri ok 78 934 13068 17 1.000 1.000 0.898 0.714 0.714
A123h-before-contract-rule botijo_in_tri ok 74 1037 15827 13 1.000 1.000 1.000 1.000 1.000
A123h-before-contract-rule feline_in_tri ok 118 2253 11508 20 1.000 1.000 1.000 1.000 1.000
A123h-before-contract-rule largest_creases ok 26 344 11998 379 1.000 1.000 0.999 0.968 0.973
A123h-whole repaired FAILED java.lang.IllegalStateException: 1 copy elements are claimed by two T-mesh elements at once at ixdar.geometry.mesh.quadlayout.embedding.Lay
A123h bolt_in_tri ok 24 70 12012 106 1.000 1.000 0.943 0.915 0.922
A123h hand_in_tri ok 42 829 10730 5 1.000 1.000 1.000 1.000 1.000
A123h fandisk_in_tri ok 32 368 12422 680 1.000 1.000 0.964 0.950 0.960
A123h elk_in_tri ok 78 934 13068 17 1.000 1.000 1.000 0.954 0.954
A123h botijo_in_tri ok 74 1037 15827 13 1.000 1.000 1.000 1.000 1.000
A123h feline_in_tri ok 118 2253 11508 20 1.000 1.000 1.000 1.000 1.000
A123h largest_creases ok 26 344 11998 379 1.000 1.000 0.999 0.968 0.973
A12h bolt_in_tri ok 24 98 11692 106 1.000 1.000 1.000 1.000 1.000
A12h hand_in_tri ok 42 850 10887 5 1.000 1.000 1.000 1.000 1.000
A12h fandisk_in_tri ok 32 1106 16871 680 1.000 1.000 0.908 0.883 0.897
A12h elk_in_tri ok 78 934 13068 17 1.000 1.000 0.898 0.714 0.714
A12h botijo_in_tri ok 74 1037 15827 13 1.000 1.000 1.000 1.000 1.000
A12h feline_in_tri ok 118 2303 11918 20 1.000 1.000 0.969 0.954 0.985
A12h largest_creases ok 26 420 19233 379 1.000 1.000 0.995 0.972 0.988
F123h-whole repaired ok 146 1820 15550 744 1.000 1.000 0.994 0.926 0.930
F123h bolt_in_tri ok 24 70 12012 106 1.000 1.000 0.943 0.915 0.922
F123h hand_in_tri ok 42 829 10730 5 1.000 1.000 1.000 1.000 1.000
F123h fandisk_in_tri ok 32 368 12422 680 1.000 1.000 0.964 0.950 0.960
F123h elk_in_tri ok 78 934 13068 17 1.000 1.000 1.000 0.954 0.954
F123h botijo_in_tri ok 74 1037 15843 13 1.000 1.000 1.000 1.000 1.000
F123h feline_in_tri ok 118 2253 11508 20 1.000 1.000 1.000 1.000 1.000
F123h largest_creases ok 26 344 11998 379 1.000 1.000 0.999 0.968 0.973
G123h bolt_in_tri ok 24 70 12012 106 1.000 1.000 0.943 0.915 0.922
G123h hand_in_tri ok 42 829 10730 5 1.000 1.000 1.000 1.000 1.000
G123h fandisk_in_tri ok 32 368 12422 680 1.000 1.000 0.964 0.950 0.960
G123h elk_in_tri ok 78 934 13068 17 1.000 1.000 1.000 0.954 0.954
G123h botijo_in_tri ok 74 1037 15843 13 1.000 1.000 1.000 1.000 1.000
G123h feline_in_tri ok 118 2253 11508 20 1.000 1.000 1.000 1.000 1.000
G123h largest_creases ok 26 344 11998 379 1.000 1.000 0.999 0.968 0.973
keep-A12h bolt_in_tri ok 24 98 11692 106 1.000 1.000 1.000 1.000 1.000
keep-A12h hand_in_tri ok 42 850 10887 5 1.000 1.000 1.000 1.000 1.000
keep-A12h fandisk_in_tri ok 32 1106 16871 680 1.000 1.000 0.908 0.883 0.897
keep-A12h elk_in_tri ok 78 934 13068 17 1.000 1.000 0.898 0.714 0.714
keep-A12h botijo_in_tri ok 74 1037 15827 13 1.000 1.000 1.000 1.000 1.000
keep-A12h feline_in_tri ok 118 2303 11918 20 1.000 1.000 0.969 0.954 0.985
keep-A12h largest_creases ok 26 420 19233 379 1.000 1.000 0.995 0.972 0.988
master bolt_in_tri ok 12 42 12630 106 1.000 0.000 0.019 0.000 0.050
master hand_in_tri ok 42 469 13124 5 0.834 0.000 0.204 0.000 0.603
master fandisk_in_tri ok 30 407 14946 680 0.970 0.000 0.338 0.030 0.221
master elk_in_tri ok 68 480 10809 17 0.950 0.000 0.409 0.066 0.259
master botijo_in_tri ok 72 526 10476 13 1.000 0.000 0.140 0.210 0.210
master feline_in_tri ok 114 1878 10197 20 1.000 0.000 0.272 0.014 0.298
master largest_creases FAILED java.lang.IllegalStateException: lazy constraints: round 1's active set is proven infeasible (certificate value 4.545e-02), so no so
```

## Plate, rolls and routing trials

### `wedge/results.md`

| Plate run | Cones | UV mean distortion | Patches | Quads |
|---|---:|---:|---:|---:|
| Original KCP13 plus 20179 axis change |20|0.2590|253|19072|
| Hard vertex guidance plus incenter and open sectors |26|0.1330|113|21022|
| Historical Bommes with curvature plus open sectors |42|0.2880|612|20196|
| Historical Bommes without curvature plus open sectors |14|0.3456|embedding failed at vertex 8440|—|

### `direct/results.md`

| Graph | Shells | Folded polygons | Triangulate node folds | Writer folds | Reload folds |
|---|---:|---:|---:|---:|---:|
| Saved breastplate library |65|1|2|5|5|
| Live breastplate |65|0|0|0|0|
| Live gorget |499|0|0|0|0|

### `rolls/results.md`

| Stock seamless constraints | Breast | Gorget |
| --- | --- | --- |
| Proposal | fails | fails |
| Reject occupied targets (nostack.log) | passes | fails |
| Reject sources on features (norepeat.log) | fails | passes |
| Both guards (single.log and candidate/verify.log) | passes | passes |
| Disable moves (verify-false.log) | passes | passes |

### `rolls/downstream.md`

| Input | Successful log in profile/ | Quads | Patches | Euler | Off-grid nodes |
| --- | --- | ---: | ---: | ---: | ---: |
| Breast | bextend.log | 18663 | 3019 | 130 | 0 |
| Gorget | gfull.log | 24771 | 7298 | 986 | 0 |

### `rolls/memory/results.md`

| Measure | Breast | Gorget |
| --- | ---: | ---: |
| Field faces | 31888 | 64140 |
| Traces | 2144 | 12568 |
| Longest trace segments | 2792 | 5905 |
| Arcs | 80758 | 275668 |
| Passages | 1134489 | 3274248 |
| Required edge splits | 1022075 | 2899373 |
| Splits on quantized zero arcs | 545949 | 1503862 |
| Faces after splits (gorget projected) | 2156796 | 6138554 |

### `rolls/trial/results.md`

| Case | Triangles below 1° | Singularities | Patches | Quads | Default iterations | Default stretched | Default sharp | 150 stretched | 150 sharp |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| original | 858 | 606 | 6633 | 28050 | 461 | 28.46% | 34.97% | 31.67% | 44.25% |
| strict | 557 | 616 | 4880 | 15711 | 222 | 48.79% | 41.08% | 49.15% | 41.39% |
| guard | 499 | 608 | 4906 | 24296 | 280 | 1.88% | 4.48% | 15.05% | 11.22% |
| locked | 473 | 602 | 4592 | 20370 | 293 | 2.67% | 3.69% | 20.09% | 19.40% |

### `rolls/trial/limit/results.md`

| Metric | Original | Local change |
|---|---:|---:|
| Steps limited by three-face region | 54 | 3 |
| Steps at 0.8 alphaMax within logging precision | 150 | 150 |
| Winners below 1% parent area | 116 | 73 |
| Winners without exact input triple | 22 | 70 |
| Singularities | 606 | 606 |
| Patches | 6633 | 6714 |
| Quads | 28050 | 25315 |
| Stretched over 5 to 1 | 31.67% | 27.44% |
| Corner below 30 degrees | 44.25% | 28.23% |

### `rolls/trial/local/results.md`

| Run | Quads | Stretched | Sharp | 95th percentile edge ratio | Longest edge mm | Median alphaMax |
|---|---:|---:|---:|---:|---:|---:|
| Baseline and unchanged3 | 28050 | 31.67% | 44.25% | 18.67 | 145.63 | .00835 |
| inplace3 | 28050 | 28.22% | 33.90% | 16.50 | 106.81 | .01233 |
| noop reconstruction | 28050 | 34.52% | 49.55% | 22.41 | 171.39 | .00815 |
| all | 28050 | 32.80% | 46.55% | 19.44 | 152.76 | .00969 |
| slide | 28050 | 30.17% | 40.25% | 17.93 | 126.99 | .01060 |
| all3 | 28044 | 29.47% | 37.24% | 17.28 | 109.21 | .01229 |
| locked3 | 28050 | 29.49% | 37.66% | 17.30 | 111.91 | .01227 |

### `rolls/trial/post/results.md`

| Method | Low-quality triangles at its stage | Stretched over 5:1 | Corner below 30° | Median limiting step |
|---|---:|---:|---:|---:|
| Original | 6757 before / 18833 after | 31.67% | 44.25% | .00835 |
| Independent before (../local/inplace3) | 5047 | 28.22% | 33.90% | .01233 |
| Independent after (greedy) | 15992 | 29.97% | 40.22% | .01212 |
| Springs before (preSpring) | 3810 | 29.07% | 37.22% | .01513 |
| Springs after (coupled) | 13109 | 30.54% | 41.63% | .01246 |

### `rolls/trial/solver/only/results.md`

| Run | Steps | Seconds | Final energy | Median center motion mm | Stretched | Sharp |
|---|---:|---:|---:|---:|---:|---:|
| baseline | 150 | 9.49 | 1446600 | 0.19 | 31.67% | 44.25% |
| areaOriginalRidge | 150 | 10.06 | 670750 | 0.37 | 29.16% | 37.42% |
| ridge | 150 | 9.49 | 1180700 | 6.55 | 16.62% | 17.96% |
| local | 150 | 9.75 | 94740 | 35.37 | 1.51% | 4.50% |
| area | 150 | 10.13 | 91780 | 35.52 | 1.44% | 4.25% |
| baseline60 | 802 | 54.44 | 265440 | 1.08 | 24.29% | 17.40% |
| ridge60 | 424 | 26.24 | 91910 | 35.44 | 1.50% | 4.21% |
| area60 | 179 | 12.00 | 91458 | 35.56 | 1.44% | 4.13% |

### `rolls/ribbon/results.md`

| Input | Faces when surviving routes are carved | After physical contraction and re-carve | Patches | Quads |
|---|---:|---:|---:|---:|
| Gorget 168 |20682|2058|14|884|
| Back 3 |11408|4386|6|1392|
| Back 86 |8102|1820|6|438|
| Sphere |1850|920|59|19116|

### `rolls/ribbon/corpus.md`

| Log by figure and model | Quads | Patches | Euler | Newton iterations | Seconds |
|---|---:|---:|---:|---:|---:|
| 10-bolt | 13574 | 42 | 2 | 10 | 2.18 |
| 10-buddha | 27735 | 2276 | 2 | 52 | 14.97 |
| 10-fandisk | 20029 | 338 | 2 | 21 | 2.99 |
| 10-feline | 10128 | 1605 | -2 | 48 | 5.51 |
| 6-hand | 17284 | 469 | 2 | 17 | 2.94 |
| 7-sphere_base | 19116 | 59 | 2 | 11 | 1.76 |
| 7-sphere_random | Refused |  |  |  |  |
| 8-block | 29530 | 151 | -4 | 31 | 4.11 |
| 8-botijo | 12879 | 718 | -8 | 23 | 4.48 |
| 8-elk | 14513 | 446 | 0 | 23 | 3.67 |
| 8-fertility | 16034 | 254 | -6 | 21 | 3.61 |
| 8-rockerarm | 17180 | 87 | 0 | 20 | 5.20 |
| 9-rockerarm | 17180 | 87 | 0 | 20 | 5.15 |

### `rolls/ribbon/paired/routing.md`

| Mesh | Method | Length | Nodes matched | After extension | Re-carve faces | Chords | Refined |
|---|---|---:|---:|---:|---:|---:|---:|
| trex | physical | 457.477 | Reference | Reference | 928344 | 369742 | 1667828 |
| trex | locked | 658.261 | 16391/16391 | 21909/31605 | 1011432 | 479702 | 1970836 |
| trex | fan | 629.059 | 16391/16391 | 21534/31605 | 963838 | 434373 | 1832584 |
| trex | route | 472.680 | 16391/16391 | 21959/31605 | 914446 | 363344 | 1641134 |
| rockerarm | physical | 23.702 | Reference | Reference | 71010 | 1712 | 74434 |
| rockerarm | locked | 39.221 | 81/81 | 81/87 | 72072 | 3300 | 78672 |
| rockerarm | fan | 38.984 | 81/81 | 81/87 | 71676 | 2901 | 77478 |
| rockerarm | route | 27.119 | 81/81 | 84/87 | 71348 | 2163 | 75674 |
| botijo | physical | 19316.431 | Reference | Reference | 34538 | 9192 | 52922 |
| botijo | locked | 28717.604 | 473/473 | 558/710 | 35488 | 10870 | 57228 |
| botijo | fan | 27626.506 | 473/473 | 563/710 | 34762 | 10278 | 55318 |
| botijo | route | 19775.533 | 473/473 | 573/710 | 33682 | 8305 | 50292 |
| feline | physical | 14449.163 | Reference | Reference | 32584 | 18756 | 70096 |
| feline | locked | 20401.772 | 1170/1170 | 1295/1603 | 34196 | 21110 | 76416 |
| feline | fan | 18653.168 | 1170/1170 | 1292/1603 | 32168 | 19108 | 70384 |
| feline | route | 15055.913 | 1170/1170 | 1300/1603 | 30772 | 17175 | 65122 |
| buddha | physical | 159.165 | Reference | Reference | 212522 | 29214 | 270950 |
| buddha | locked | 238.965 | 1465/1465 | 1784/2278 | 228212 | 52333 | 332878 |
| buddha | fan | 237.020 | 1465/1465 | 1719/2278 | 223038 | 47651 | 318340 |
| buddha | route | 165.313 | 1465/1465 | 1687/2278 | 215706 | 36246 | 288198 |

## Historical scene sweeps

The original per-model run seconds include startup effects. Each block shows model, outcome, quads / patches and seconds. The final two production-mode tables are in the handover, including local reruns. The block called regular failed during staging and is excluded from comparisons.

```text

after-creases
block_in_tri  finished  21882 / 151  4.5
bolt_in_tri  finished  12437 / 55  1.6
botijo_in_tri  finished  12635 / 665  3.6
buddha_in_tri  finished  20304 / 2276  10.8
elk_in_tri  finished  15584 / 572  2.5
fandisk_in_tri  finished  16489 / 182  2.1
feline_in_tri  finished  10014 / 1618  4.2
fertility_in_tri  finished  13072 / 254  2.3
hand_in_tri  finished  15362 / 480  2.0
rockerarm_in_tri  finished  12702 / 87  4.1
sphere_base_in_tri  finished  17051 / 59  1.2

after-default
block_in_tri  finished  21882 / 151  4.3
bolt_in_tri  finished  12422 / 42  1.6
botijo_in_tri  finished  12111 / 718  3.5
buddha_in_tri  finished  20304 / 2276  10.7
elk_in_tri  finished  12789 / 446  2.3
fandisk_in_tri  finished  15163 / 338  2.0
feline_in_tri  finished  9872 / 1605  4.0
fertility_in_tri  finished  13056 / 254  2.5
hand_in_tri  finished  12191 / 469  2.1
rockerarm_in_tri  finished  12629 / 87  3.6
sphere_base_in_tri  finished  17051 / 59  1.4

before-creases
block_in_tri  finished  21882 / 151  4.2
bolt_in_tri  finished  12630 / 42  1.5
botijo_in_tri  finished  10476 / 526  3.1
buddha_in_tri  finished  20304 / 2276  10.9
elk_in_tri  finished  10809 / 480  2.4
fandisk_in_tri  finished  14946 / 407  1.9
feline_in_tri  finished  10197 / 1878  3.8
fertility_in_tri  finished  13056 / 254  2.2
hand_in_tri  finished  13124 / 469  1.8
rockerarm_in_tri  finished  12629 / 87  3.6
sphere_base_in_tri  finished  17051 / 59  1.2

before-default
block_in_tri  finished  21882 / 151  4.5
bolt_in_tri  finished  12422 / 42  1.8
botijo_in_tri  finished  12111 / 718  3.4
buddha_in_tri  finished  20304 / 2276  10.9
elk_in_tri  finished  12789 / 446  2.3
fandisk_in_tri  finished  15163 / 338  2.1
feline_in_tri  finished  9872 / 1605  3.6
fertility_in_tri  finished  13072 / 254  2.4
hand_in_tri  finished  12191 / 469  1.8
rockerarm_in_tri  finished  12629 / 87  3.6
sphere_base_in_tri  finished  17051 / 59  1.2

final-creases
block_in_tri  finished  21882 / 151  4.3
bolt_in_tri  finished  12012 / 70  1.8
botijo_in_tri  finished  15821 / 1037  15.9
buddha_in_tri  finished  20304 / 2276  10.8
elk_in_tri  finished  13068 / 934  3.0
fandisk_in_tri  finished  12422 / 368  2.0
feline_in_tri  finished  11508 / 2253  4.2
fertility_in_tri  finished  13056 / 254  2.6
hand_in_tri  finished  10730 / 829  2.5
rockerarm_in_tri  finished  12742 / 95  4.2
sphere_base_in_tri  finished  17051 / 59  1.6

final-default
block_in_tri  finished  21882 / 151  4.4
bolt_in_tri  finished  12422 / 42  1.8
botijo_in_tri  finished  12132 / 718  5.7
buddha_in_tri  finished  20304 / 2276  16.6
elk_in_tri  finished  12789 / 446  3.0
fandisk_in_tri  finished  15163 / 338  2.3
feline_in_tri  finished  9844 / 1605  5.1
fertility_in_tri  finished  13056 / 254  4.1
hand_in_tri  finished  12191 / 469  2.3
rockerarm_in_tri  finished  12629 / 87  3.7
sphere_base_in_tri  finished  17051 / 59  1.8

creases
block_in_tri  finished  21129 / 151  4.0
bolt_in_tri  finished  11348 / 70  1.6
botijo_in_tri  timeout  -  10.0
buddha_in_tri  timeout  -  10.1
elk_in_tri  finished  12920 / 934  4.2
fandisk_in_tri  finished  12368 / 368  2.2
feline_in_tri  timeout  -  10.1
fertility_in_tri  finished  11081 / 254  3.7
hand_in_tri  finished  14500 / 829  2.5
rockerarm_in_tri  finished  12790 / 95  4.0
sphere_base_in_tri  finished  15104 / 59  1.3

default
block_in_tri  finished  21129 / 151  4.4
bolt_in_tri  finished  13142 / 42  2.0
botijo_in_tri  finished  11874 / 718  4.5
buddha_in_tri  timeout  -  10.1
elk_in_tri  finished  12629 / 446  3.5
fandisk_in_tri  finished  15163 / 338  2.2
feline_in_tri  finished  9794 / 1605  5.4
fertility_in_tri  finished  11081 / 254  3.5
hand_in_tri  finished  12049 / 469  1.9
rockerarm_in_tri  finished  12623 / 87  3.5
sphere_base_in_tri  finished  15104 / 59  1.3

regular
block  failed  -  1.3
bolt  failed  -  1.2
botijo  failed  -  1.1
buddha  failed  -  1.2
elk  failed  -  1.1
fandisk  failed  -  1.2
feline  failed  -  1.2
fertility  failed  -  1.2
hand  failed  -  1.2
rockerarm  failed  -  1.1
sphere_base  failed  -  1.2

as_is
breast  failed  -  1.2

full_largest_creases
breast  finished  11998 / 344  4.3

full_repaired
breast  finished  15550 / 1820  26.2

largest_creases
breast  failed  -  2.0

largest_free
breast  finished  16934 / 174  3.1

repaired
breast  failed  -  2.3
```

## Paired replay and solver measurements

From `rolls/ribbon/paired/`. These columns retain the case names, timings and quality measurements. The same run may appear as a control in multiple studies. `bad_pct` counts quads with a corner below 30 degrees. `seconds` and `ms` use different scopes. The timing trials measure Newton alone.

### metrics.csv

```csv
case,quads,patches,bad_pct,aspect95,degenerate,seconds,peak_MiB,flips,rejects,euler,bad_count
trex-physical,33654,31647,15.96244131455399,18.631838477537674,0,109.242,10682.42578125,0,0,-42,5372
trex-compact,33891,31647,22.144522144522146,18.840721461616162,0,123.111,10998.3515625,0,0,-42,7505
botijo-physical,12132,718,0.31322123310253874,1.9585108845128956,0,4.444,878.8125,0,0,-8,38
botijo-ordered,12879,718,0.2795248078266946,1.957548917617463,0,4.505,753.1796875,0,0,-8,36
botijo-queued,12879,718,0.2795248078266946,1.957548917617463,0,4.17,817.1484375,0,0,-8,36
feline-physical,9872,1605,0.8914100486223663,2.6158784401798054,0,4.817,750.79296875,0,0,-2,88
feline-ordered,10128,1605,0.84913112164297,2.522315005861065,0,5.521,790.6640625,0,0,-2,86
feline-queued,10128,1605,0.84913112164297,2.522315005861065,0,4.876,816.8515625,0,0,-2,86
rockerarm-physical,12629,87,0.46717871565444613,1.8607011337209833,0,5.538,936.9140625,0,0,0,59
rockerarm-ordered,17180,87,0.45401629802095456,1.8377764226107538,0,5.16,1153.171875,0,0,0,78
rockerarm-queued,17180,87,0.45401629802095456,1.8377764226107538,0,5.121,1070.453125,0,0,0,78
buddha-physical,20304,2276,0.6698187549251379,2.1419726096268668,0,11.98,2555.9609375,0,0,2,136
buddha-ordered,27735,2276,0.5768884081485488,2.0533155990438283,0,15.095,3380.8828125,0,0,2,160
buddha-queued,27735,2276,0.5768884081485488,2.0533155990438283,0,14.249,3575.8984375,0,0,2,160
elk-physical,12789,446,0.46915317851278443,2.0506102038761944,0,3.526,625.56640625,0,0,0,60
elk-ordered,14513,446,0.378970578102391,2.0303554034173183,0,3.611,617.09765625,0,0,0,55
elk-queued,14513,446,0.378970578102391,2.0303554034173183,0,3.549,597.3984375,0,0,0,55
fertility-physical,13056,254,0.1608455882352941,1.619751165023421,0,3.643,640.6953125,0,0,-6,21
fertility-ordered,16034,254,0.18710240738430836,1.652537758450516,0,3.648,668.984375,0,0,-6,30
fertility-queued,16034,254,0.18710240738430836,1.652537758450516,0,3.894,707.78125,0,0,-6,30
block-physical,21882,151,0.08682935746275477,1.935956866222377,0,4.368,728.12109375,0,0,-4,19
block-ordered,29530,151,0.09820521503555707,1.952114968514036,0,4.304,804.171875,0,0,-4,29
block-queued,29530,151,0.09820521503555707,1.952114968514036,0,4.215,761.66796875,0,0,-4,29
bolt-physical,12422,42,0.4669135404926743,2.202329812578905,0,2.273,372.23046875,0,0,2,58
bolt-ordered,13574,42,0.41992043612789154,2.2029287384894407,0,2.371,334.3984375,0,0,2,57
bolt-queued,13574,42,0.41992043612789154,2.2029287384894407,0,2.137,322.54296875,0,0,2,57
fandisk-physical,15163,338,0.38910505836575876,2.0171145686118677,0,2.937,454.71484375,0,0,2,59
fandisk-ordered,20029,338,0.3295221928204104,1.9976974888154253,0,2.993,560.3671875,0,0,2,66
fandisk-queued,20029,338,0.3295221928204104,1.9976974888154253,0,3.0,531.47265625,0,0,2,66
hand-physical,12191,469,0.6562218029694036,2.001637169079258,0,2.858,557.01171875,0,0,2,80
hand-ordered,17284,469,0.6132839620458228,2.066681392167632,0,2.918,520.63671875,0,0,2,106
hand-queued,17284,469,0.6132839620458228,2.066681392167632,0,2.792,511.18359375,0,0,2,106
sphere_base-physical,17051,59,2.0995836021347722,2.1720632785893494,0,1.867,228.38671875,0,0,2,358
sphere_base-ordered,19116,59,2.1657250470809792,2.193110799636936,0,1.869,232.73046875,0,0,2,414
sphere_base-queued,19116,59,2.1657250470809792,2.193110799636936,0,1.764,228.28125,0,0,2,414
```

### comparison.csv

```csv
case,quads,patches,bad_pct,aspect95,degenerate,seconds,peak_MiB,flips,rejects,euler
block-physical,21882,151,0.08682935746275477,1.935956866222377,0,4.368,728.12109375,0,0,-4
block-ordered,29530,151,0.09820521503555707,1.952114968514036,0,4.304,804.171875,0,0,-4
bolt-physical,12422,42,0.4669135404926743,2.202329812578905,0,2.273,372.23046875,0,0,2
bolt-ordered,13574,42,0.41992043612789154,2.2029287384894407,0,2.371,334.3984375,0,0,2
botijo-physical,12132,718,0.31322123310253874,1.9585108845128956,0,4.444,878.8125,0,0,-8
botijo-ordered,12879,718,0.2795248078266946,1.957548917617463,0,4.505,753.1796875,0,0,-8
buddha-physical,20304,2276,0.6698187549251379,2.1419726096268668,0,11.98,2555.9609375,0,0,2
buddha-ordered,27735,2276,0.5768884081485488,2.0533155990438283,0,15.095,3380.8828125,0,0,2
elk-physical,12789,446,0.46915317851278443,2.0506102038761944,0,3.526,625.56640625,0,0,0
elk-ordered,14513,446,0.378970578102391,2.0303554034173183,0,3.611,617.09765625,0,0,0
fandisk-physical,15163,338,0.38910505836575876,2.0171145686118677,0,2.937,454.71484375,0,0,2
fandisk-ordered,20029,338,0.3295221928204104,1.9976974888154253,0,2.993,560.3671875,0,0,2
feline-physical,9872,1605,0.8914100486223663,2.6158784401798054,0,4.817,750.79296875,0,0,-2
feline-ordered,10128,1605,0.84913112164297,2.522315005861065,0,5.521,790.6640625,0,0,-2
fertility-physical,13056,254,0.1608455882352941,1.619751165023421,0,3.643,640.6953125,0,0,-6
fertility-ordered,16034,254,0.18710240738430836,1.652537758450516,0,3.648,668.984375,0,0,-6
hand-physical,12191,469,0.6562218029694036,2.001637169079258,0,2.858,557.01171875,0,0,2
hand-ordered,17284,469,0.6132839620458228,2.066681392167632,0,2.918,520.63671875,0,0,2
rockerarm-physical,12629,87,0.46717871565444613,1.8607011337209833,0,5.538,936.9140625,0,0,0
rockerarm-ordered,17180,87,0.45401629802095456,1.8377764226107538,0,5.16,1153.171875,0,0,0
sphere_base-physical,17051,59,2.0995836021347722,2.1720632785893494,0,1.867,228.38671875,0,0,2
sphere_base-ordered,19116,59,2.1657250470809792,2.193110799636936,0,1.869,232.73046875,0,0,2
```

### routing.csv

```csv
case,quads,patches,bad_pct,aspect95,degenerate,seconds,peak_MiB,flips,rejects,euler,bad_count,refined
gorget-168-compact,884,14,0.0,1.8850518029057255,0,6.886,,0,0,2,0,5234
gorget-168-routed,800,14,0.0,2.062715287891769,0,6.823,,0,0,2,0,3368
back-3-compact,1392,6,0.0,1.3778185838843986,0,4.09,,0,0,2,0,5984
back-3-routed,748,6,0.0,1.4929241311517352,0,4.119,,0,0,2,0,4552
back-86-compact,438,6,0.0,1.5055162502380979,0,3.83,,0,0,2,0,2806
back-86-routed,350,6,0.0,1.2206095327979796,0,3.833,,0,0,2,0,1912
trex-physical,33654,31647,15.96244131455399,18.631838477537674,0,109.242,10682.42578125,0,0,-42,5372,1667828
trex-compact,33891,31647,22.144522144522146,18.840721461616162,0,123.111,10998.3515625,0,0,-42,7505,1951506
trex-routed,33625,31647,17.005204460966542,20.47312521097523,0,177.426,10636.546875,0,0,-42,5718,1628826
botijo-physical,12132,718,0.31322123310253874,1.9585108845128956,0,4.444,878.8125,0,0,-8,38,52922
botijo-queued,12879,718,0.2795248078266946,1.957548917617463,0,4.17,817.1484375,0,0,-8,36,56770
botijo-routed,11874,718,0.30318342597271347,1.967092676419407,0,9.362,681.37890625,0,0,-8,36,50030
feline-physical,9872,1605,0.8914100486223663,2.6158784401798054,0,4.817,750.79296875,0,0,-2,88,70096
feline-queued,10128,1605,0.84913112164297,2.522315005861065,0,4.876,816.8515625,0,0,-2,86,74844
feline-routed,9794,1605,0.8780886256891974,2.592355989670115,0,11.577,822.09765625,0,0,-2,86,63980
rockerarm-physical,12629,87,0.46717871565444613,1.8607011337209833,0,5.538,936.9140625,0,0,0,59,74434
rockerarm-queued,17180,87,0.45401629802095456,1.8377764226107538,0,5.121,1070.453125,0,0,0,78,76866
rockerarm-routed,12623,87,0.4832448704745306,1.8401933851013745,0,11.638,949.98828125,0,0,0,61,74504
buddha-physical,20304,2276,0.6698187549251379,2.1419726096268668,0,11.98,2555.9609375,0,0,2,136,270950
buddha-queued,27735,2276,0.5768884081485488,2.0533155990438283,0,14.249,3575.8984375,0,0,2,160,331266
buddha-routed,20484,2276,0.6981058387033783,2.158003473519,0,30.077,3053.05859375,0,0,2,143,288438
elk-physical,12789,446,0.46915317851278443,2.0506102038761944,0,3.526,625.56640625,0,0,0,60,32624
elk-queued,14513,446,0.378970578102391,2.0303554034173183,0,3.549,597.3984375,0,0,0,55,36248
elk-routed,12629,446,0.4196690157573838,2.032707158199727,0,6.971,490.7734375,0,0,0,53,30916
fertility-physical,13056,254,0.1608455882352941,1.619751165023421,0,3.643,640.6953125,0,0,-6,21,36790
fertility-queued,16034,254,0.18710240738430836,1.652537758450516,0,3.894,707.78125,0,0,-6,30,40314
fertility-routed,11081,254,0.16244021297716812,1.6599379290142973,0,7.327,679.75390625,0,0,-6,18,35636
block-physical,21882,151,0.08682935746275477,1.935956866222377,0,4.368,728.12109375,0,0,-4,19,41868
block-queued,29530,151,0.09820521503555707,1.952114968514036,0,4.215,761.66796875,0,0,-4,29,44980
block-routed,21129,151,0.11832079132945242,1.9613874220317284,0,8.079,747.90234375,0,0,-4,25,41570
bolt-physical,12422,42,0.4669135404926743,2.202329812578905,0,2.273,372.23046875,0,0,2,58,8102
bolt-queued,13574,42,0.41992043612789154,2.2029287384894407,0,2.137,322.54296875,0,0,2,57,8252
bolt-routed,13142,42,0.4641607061330087,2.2504743450200357,0,4.916,335.67578125,0,0,2,61,7924
fandisk-physical,15163,338,0.38910505836575876,2.0171145686118677,0,2.937,454.71484375,0,0,2,59,23754
fandisk-queued,20029,338,0.3295221928204104,1.9976974888154253,0,3.0,531.47265625,0,0,2,66,27132
fandisk-routed,15163,338,0.3759150563872585,2.0200736313928638,0,6.131,513.55078125,0,0,2,57,22932
hand-physical,12191,469,0.6562218029694036,2.001637169079258,0,2.858,557.01171875,0,0,2,80,22684
hand-queued,17284,469,0.6132839620458228,2.066681392167632,0,2.792,511.18359375,0,0,2,106,26018
hand-routed,12049,469,0.5809610756079343,2.016663233616962,0,5.793,405.765625,0,0,2,70,21140
sphere_base-physical,17051,59,2.0995836021347722,2.1720632785893494,0,1.867,228.38671875,0,0,2,358,2058
sphere_base-queued,19116,59,2.1657250470809792,2.193110799636936,0,1.764,228.28125,0,0,2,414,2234
sphere_base-routed,15104,59,2.3040254237288136,2.1723384879341956,0,3.528,201.29296875,0,0,2,348,1824
```

### newton.csv

```csv
case,quads,patches,bad_pct,aspect95,degenerate,seconds,peak_MiB,flips,rejects,euler,bad_count,refined,energy
trex-routed,33625,31647,17.005204460966542,20.47312521097523,0,177.426,10636.546875,0,0,-42,5718,1628826,568050.0
trex-raw,33625,31647,17.026022304832715,20.600612639855402,0,56.071,8487.9375,0,0,-42,5725,1628826,1.5147e+26
trex-start,33625,31647,17.026022304832715,20.600612639855402,0,62.114,8545.7890625,0,0,-42,5725,1628826,570910.0
trex-long,33625,31647,16.398513011152417,18.571295801693925,0,147.623,10681.78515625,0,0,-42,5514,1628826,517250.0
trex-lanes,33604,31647,16.77181287941912,19.963742605040455,0,74.231,10572.09765625,0,0,-42,5636,1628826,445090.0
rockerarm-routed,12623,87,0.4832448704745306,1.8401933851013745,0,11.638,949.98828125,0,0,0,61,74504,38571.0
rockerarm-lanes,12623,87,0.4911669175314901,1.8436573058186874,0,14.609,997.26953125,0,0,0,62,74504,38568.0
botijo-routed,11874,718,0.30318342597271347,1.967092676419407,0,9.362,681.37890625,0,0,-8,36,50030,37735.0
botijo-lanes,11844,718,0.32083755488010807,1.974995612954148,0,12.78,756.7578125,0,0,-8,38,50030,37701.0
feline-routed,9794,1605,0.8780886256891974,2.592355989670115,0,11.577,822.09765625,0,0,-2,86,63980,32143.0
feline-lanes,9794,1605,0.8882989585460487,2.5904943372018696,0,15.096,679.5234375,0,0,-2,87,63980,32124.0
buddha-routed,20484,2276,0.6981058387033783,2.158003473519,0,30.077,3053.05859375,0,0,2,143,288438,61327.0
buddha-lanes,20484,2276,0.6834602616676431,2.159802924725388,0,18.496,3261.23046875,0,0,2,140,288438,61328.0
gorget-168-routed,800,14,0.0,2.062715287891769,0,6.823,,0,0,2,0,3368,2485.4
gorget-168-lanes,800,14,0.0,2.0663461428821397,0,8.027,,0,0,2,0,3368,2485.4
back-3-routed,748,6,0.0,1.4929241311517352,0,4.119,,0,0,2,0,4552,2907.4
back-3-lanes,748,6,0.0,1.4929928332291802,0,4.964,,0,0,2,0,4552,2907.4
back-86-routed,350,6,0.0,1.2206095327979796,0,3.833,,0,0,2,0,1912,1712.2
back-86-lanes,350,6,0.0,1.220656807006643,0,3.801,,0,0,2,0,1912,1712.2
```

### ridge.csv

```csv
case,quads,patches,bad_pct,aspect95,degenerate,seconds,peak_MiB,flips,rejects,euler,bad_count,refined,energy
trex-routed,33625,31647,17.005204460966542,20.47312521097523,0,177.426,10636.546875,0,0,-42,5718,1628826,568050.0
trex-long,33625,31647,16.398513011152417,18.571295801693925,0,147.623,10681.78515625,0,0,-42,5514,1628826,517250.0
trex-caps,33625,31647,11.363568773234201,11.836291131207823,0,87.711,10566.94921875,0,0,-42,3821,1628826,497430.0
trex-blockridge,33625,31647,2.4981412639405205,5.823036199611553,0,121.82,10709.94140625,0,0,-42,840,1628826,213620.0
```

### damping.csv

```csv
case,quads,patches,bad_pct,aspect95,degenerate,seconds,peak_MiB,flips,rejects,euler,bad_count,refined,energy
trex-routed,33625,31647,17.005204460966542,20.47312521097523,0,177.426,10636.546875,0,0,-42,5718,1628826,568050.0
trex-long,33625,31647,16.398513011152417,18.571295801693925,0,147.623,10681.78515625,0,0,-42,5514,1628826,517250.0
trex-caps,33625,31647,11.363568773234201,11.836291131207823,0,87.711,10566.94921875,0,0,-42,3821,1628826,497430.0
trex-blockridge,33625,31647,2.4981412639405205,5.823036199611553,0,121.82,10709.94140625,0,0,-42,840,1628826,213620.0
trex-localridge,33625,31647,1.7219330855018589,3.350713748799156,0,110.67,10689.80859375,0,0,-42,579,1628826,98791.0
rockerarm-routed,12623,87,0.4832448704745306,1.8401933851013745,0,11.638,949.98828125,0,0,0,61,74504,38571.0
rockerarm-localridge,12623,87,0.4911669175314901,1.8400751873265622,0,5.359,919.7109375,0,0,0,62,74504,38571.0
botijo-routed,11874,718,0.30318342597271347,1.967092676419407,0,9.362,681.37890625,0,0,-8,36,50030,37735.0
botijo-localridge,11874,718,0.30318342597271347,1.965947644737138,0,4.468,682.41015625,0,0,-8,36,50030,37735.0
feline-routed,9794,1605,0.8780886256891974,2.592355989670115,0,11.577,822.09765625,0,0,-2,86,63980,32143.0
feline-localridge,9794,1605,0.8780886256891974,2.5927647466681467,0,4.888,712.50390625,0,0,-2,86,63980,32144.0
buddha-routed,20484,2276,0.6981058387033783,2.158003473519,0,30.077,3053.05859375,0,0,2,143,288438,61327.0
buddha-localridge,20484,2276,0.6688146846319079,2.158344347404715,0,13.157,2999.390625,0,0,2,137,288438,61332.0
gorget-168-routed,800,14,0.0,2.062715287891769,0,6.823,,0,0,2,0,3368,2485.4
gorget-168-localridge,800,14,0.0,2.0627029064438176,0,3.402,,0,0,2,0,3368,2485.4
back-3-routed,748,6,0.0,1.4929241311517352,0,4.119,,0,0,2,0,4552,2907.4
back-3-localridge,748,6,0.0,1.4929278352366184,0,2.383,,0,0,2,0,4552,2907.4
back-86-routed,350,6,0.0,1.2206095327979796,0,3.833,,0,0,2,0,1912,1712.2
back-86-localridge,350,6,0.0,1.2206088594900946,0,2.601,,0,0,2,0,1912,1712.2
elk-routed,12629,446,0.4196690157573838,2.032707158199727,0,6.971,490.7734375,0,0,0,53,30916,39462.0
elk-localridge,12629,446,0.4117507324412068,2.031941214374501,0,3.79,488.26171875,0,0,0,52,30916,39462.0
fertility-routed,11081,254,0.16244021297716812,1.6599379290142973,0,7.327,679.75390625,0,0,-6,18,35636,37107.0
fertility-localridge,11081,254,0.16244021297716812,1.6599666388708283,0,3.869,620.546875,0,0,-6,18,35636,37107.0
block-routed,21129,151,0.11832079132945242,1.9613874220317284,0,8.079,747.90234375,0,0,-4,25,41570,65096.0
block-localridge,21129,151,0.11832079132945242,1.9616890023591818,0,4.205,719.7890625,0,0,-4,25,41570,65095.0
bolt-routed,13142,42,0.4641607061330087,2.2504743450200357,0,4.916,335.67578125,0,0,2,61,7924,37374.0
bolt-localridge,13142,42,0.4565515142291888,2.250471656056465,0,2.612,345.40625,0,0,2,60,7924,37374.0
fandisk-routed,15163,338,0.3759150563872585,2.0200736313928638,0,6.131,513.55078125,0,0,2,57,22932,47346.0
fandisk-localridge,15163,338,0.3759150563872585,2.0200528121422843,0,3.366,480.90625,0,0,2,57,22932,47346.0
hand-routed,12049,469,0.5809610756079343,2.016663233616962,0,5.793,405.765625,0,0,2,70,21140,37543.0
hand-localridge,12049,469,0.5809610756079343,2.016675279578007,0,3.221,438.94140625,0,0,2,70,21140,37543.0
sphere_base-routed,15104,59,2.3040254237288136,2.1723384879341956,0,3.528,201.29296875,0,0,2,348,1824,51802.0
sphere_base-localridge,15104,59,2.3040254237288136,2.1723375901427735,0,2.091,180.66015625,0,0,2,348,1824,51802.0
```

### timings.csv

```csv
mesh,repeats,global_steps,local_steps,global_median_ms,local_median_ms,change_pct
back-3,4,6,6,22.843,23.225,1.7
back-86,4,6,6,9.663,9.689,0.3
block,4,17,15,277.632,253.076,-8.8
bolt,4,24,24,58.939,57.474,-2.5
botijo,4,22,21,321.413,304.57,-5.2
buddha,4,41,36,3667.02,3285.517,-10.4
elk,4,20,20,155.207,154.89,-0.2
fandisk,4,20,20,135.423,138.106,2.0
feline,4,48,35,563.065,432.354,-23.2
fertility,4,18,18,217.837,206.923,-5.0
gorget-168,4,7,7,13.687,13.465,-1.6
hand,4,16,16,88.622,95.745,8.0
rockerarm,4,20,20,613.688,614.251,0.1
sphere_base,4,10,10,12.491,13.303,6.5
trex,2,6,6,18564.61,5266.345,-71.6
```

### timing-trials.csv

```csv
mesh,run,local,ms,steps,energy,flips
back-3,-2,false,37.8273,2,2910.1367,0
back-3,-1,true,27.4646,2,2910.1367,0
back-3,0,false,28.4809,6,2907.4121,0
back-3,1,true,24.4946,6,2907.4121,0
back-3,2,true,24.1054,6,2907.4121,0
back-3,3,false,22.1787,6,2907.4121,0
back-3,4,false,21.7524,6,2907.4121,0
back-3,5,true,22.3453,6,2907.4121,0
back-3,6,true,22.2916,6,2907.4121,0
back-3,7,false,23.5066,6,2907.4121,0
back-86,-2,false,13.9018,2,1713.5181,0
back-86,-1,true,13.8552,2,1713.5181,0
back-86,0,false,25.8692,6,1712.1892,0
back-86,1,true,19.8878,6,1712.1892,0
back-86,2,true,9.9379,6,1712.1892,0
back-86,3,false,9.7617,6,1712.1892,0
back-86,4,false,9.5646,6,1712.1892,0
back-86,5,true,9.2218,6,1712.1892,0
back-86,6,true,9.4401,6,1712.1892,0
back-86,7,false,8.5733,6,1712.1892,0
block,-2,false,147.7496,2,177756.86,0
block,-1,true,86.1753,2,139001.47,0
block,0,false,290.1626,17,65096.317,0
block,1,true,249.8594,15,65095.051,0
block,2,true,256.5752,15,65095.051,0
block,3,false,274.6253,17,65096.317,0
block,4,false,280.6379,17,65096.317,0
block,5,true,256.2925,15,65095.051,0
block,6,true,248.0947,15,65095.051,0
block,7,false,273.6656,17,65096.317,0
bolt,-2,false,48.2664,2,55208.694,0
bolt,-1,true,33.3207,2,55694.598,0
bolt,0,false,100.9223,24,37373.626,0
bolt,1,true,62.1009,24,37373.629,0
bolt,2,true,74.3407,24,37373.629,0
bolt,3,false,62.4507,24,37373.626,0
bolt,4,false,55.4265,24,37373.626,0
bolt,5,true,51.8190,24,37373.629,0
bolt,6,true,52.8463,24,37373.629,0
bolt,7,false,50.7562,24,37373.626,0
botijo,-2,false,153.3945,2,144128.02,0
botijo,-1,true,106.7949,2,144105.50,0
botijo,0,false,354.5621,22,37734.502,0
botijo,1,true,303.0789,21,37735.354,0
botijo,2,true,300.0132,21,37735.354,0
botijo,3,false,316.9888,22,37734.502,0
botijo,4,false,314.2369,22,37734.502,0
botijo,5,true,306.0608,21,37735.354,0
botijo,6,true,306.4828,21,37735.354,0
botijo,7,false,325.8370,22,37734.502,0
buddha,-2,false,628.2267,2,310102.28,0
buddha,-1,true,608.5307,2,305899.83,0
buddha,0,false,3692.9717,41,61326.563,0
buddha,1,true,3300.7124,36,61331.918,0
buddha,2,true,3272.8479,36,61331.918,0
buddha,3,false,3649.7006,41,61326.563,0
buddha,4,false,3684.3386,41,61326.563,0
buddha,5,true,3298.1851,36,61331.918,0
buddha,6,true,3225.9293,36,61331.918,0
buddha,7,false,3636.9351,41,61326.563,0
elk,-2,false,124.5764,2,68212.851,0
elk,-1,true,59.5452,2,68288.654,0
elk,0,false,200.4367,20,39462.347,0
elk,1,true,160.5464,20,39462.231,0
elk,2,true,149.2342,20,39462.231,0
elk,3,false,146.3302,20,39462.347,0
elk,4,false,148.9188,20,39462.347,0
elk,5,true,148.2157,20,39462.231,0
elk,6,true,177.8182,20,39462.231,0
elk,7,false,161.4956,20,39462.347,0
fandisk,-2,false,98.4173,2,103723.84,0
fandisk,-1,true,48.9837,2,103729.80,0
fandisk,0,false,145.5186,20,47345.635,0
fandisk,1,true,139.7825,20,47345.643,0
fandisk,2,true,136.4286,20,47345.643,0
fandisk,3,false,131.5488,20,47345.635,0
fandisk,4,false,131.1928,20,47345.635,0
fandisk,5,true,141.2204,20,47345.643,0
fandisk,6,true,131.8127,20,47345.643,0
fandisk,7,false,139.2982,20,47345.635,0
feline,-2,false,182.3343,2,124693.56,0
feline,-1,true,113.2305,2,123803.35,0
feline,0,false,591.3783,48,32143.177,0
feline,1,true,437.3604,35,32143.596,0
feline,2,true,445.0263,35,32143.596,0
feline,3,false,561.9275,48,32143.177,0
feline,4,false,564.2017,48,32143.177,0
feline,5,true,425.4894,35,32143.596,0
feline,6,true,427.3476,35,32143.596,0
feline,7,false,552.3926,48,32143.177,0
fertility,-2,false,123.7968,2,53081.794,0
fertility,-1,true,82.0459,2,53105.106,0
fertility,0,false,223.2887,18,37106.520,0
fertility,1,true,205.0880,18,37106.540,0
fertility,2,true,207.1977,18,37106.540,0
fertility,3,false,250.4352,18,37106.520,0
fertility,4,false,212.3845,18,37106.520,0
fertility,5,true,212.1882,18,37106.540,0
fertility,6,true,206.6477,18,37106.540,0
fertility,7,false,203.5444,18,37106.520,0
gorget-168,-2,false,22.0398,2,2508.3408,0
gorget-168,-1,true,20.4908,2,2508.3411,0
gorget-168,0,false,40.2959,7,2485.4278,0
gorget-168,1,true,16.7239,7,2485.4278,0
gorget-168,2,true,13.4712,7,2485.4278,0
gorget-168,3,false,13.0733,7,2485.4278,0
gorget-168,4,false,13.0460,7,2485.4278,0
gorget-168,5,true,13.1212,7,2485.4278,0
gorget-168,6,true,13.4580,7,2485.4278,0
gorget-168,7,false,14.3005,7,2485.4278,0
hand,-2,false,87.3819,2,76237.149,0
hand,-1,true,60.4609,2,76262.455,0
hand,0,false,99.4455,16,37542.809,0
hand,1,true,111.9750,16,37542.802,0
hand,2,true,98.3225,16,37542.802,0
hand,3,false,88.7225,16,37542.809,0
hand,4,false,87.0162,16,37542.809,0
hand,5,true,93.1668,16,37542.802,0
hand,6,true,91.8640,16,37542.802,0
hand,7,false,88.5217,16,37542.809,0
rockerarm,-2,false,212.9156,2,67536.490,0
rockerarm,-1,true,167.9047,2,67537.020,0
rockerarm,0,false,633.0018,20,38571.153,0
rockerarm,1,true,612.8082,20,38571.184,0
rockerarm,2,true,621.1498,20,38571.184,0
rockerarm,3,false,614.0582,20,38571.153,0
rockerarm,4,false,600.1794,20,38571.153,0
rockerarm,5,true,606.7037,20,38571.184,0
rockerarm,6,true,615.6946,20,38571.184,0
rockerarm,7,false,613.3180,20,38571.153,0
sphere_base,-2,false,11.7443,2,65579.904,0
sphere_base,-1,true,12.2037,2,65579.903,0
sphere_base,0,false,35.8250,10,51801.526,0
sphere_base,1,true,14.8087,10,51801.526,0
sphere_base,2,true,12.0472,10,51801.526,0
sphere_base,3,false,12.8623,10,51801.526,0
sphere_base,4,false,12.1197,10,51801.526,0
sphere_base,5,true,10.6146,10,51801.526,0
sphere_base,6,true,14.5582,10,51801.526,0
sphere_base,7,false,10.0681,10,51801.526,0
trex,-2,false,7733.4583,2,568964.37,0
trex,-1,true,3435.5084,2,547370.35,0
trex,0,false,18318.6385,6,568048.18,0
trex,1,true,5231.2817,6,497428.11,0
trex,2,true,5301.4082,6,497428.11,0
trex,3,false,18810.5811,6,568048.18,0
trex,4,true,51151.4394,111,98791.299,0
```

## Initial armor audit and discarded geometry controls

From `rolls/ribbon/audit/`. These reflect the earlier pipeline with the input fold check. The main handover has the later production counts. The probes changed disposable inputs to localize issues. Do not apply them to source assets. Fold counts are a screen on the input alone.

### assemblies.csv

```csv
assembly,status,wall_s,pipeline_s,newton_s,triangles,parts,folds,uncovered,quads,iterations,flips,rejected,log
breast,extracted,15.453,14.159,1.55634,30476,65,0,,19111,66,0,0,breast-audit.log
tassets,extracted,9.609,7.825,1.46815,164224,16,0,,23024,27,0,0,tassets-audit.log
back,uncovered,38.032,,,80208,164,0,2,,,,,back-audit.log
gorget,uncovered,85.062,,,55864,499,0,6,,,,,gorget.log
vambraces,uncovered,36.329,,,129520,102,0,20,,,,,vambraces-audit.log
cuisses,uncovered,99.781,,,87456,282,0,2,,,,,cuisses-audit.log
sabatons,uncovered,74.297,,,79160,234,0,4,,,,,sabatons-audit.log
besagew,folded,0.875,,,127032,24,28,,,,,,besagew.log
greaves,folded,1.031,,,172696,104,14,,,,,,greaves.log
pauldrons,folded,1.969,,,299664,18,4,,,,,,pauldrons.log
gauntlets,folded,3.109,,,519288,180,74,,,,,,gauntlets.log
gauntlets-grip,folded,3.141,,,520264,180,68,,,,,,gauntlets-grip.log
```

### affected.csv

```csv
assembly,part,first_face,triangles,folds,face_ids,source_tags,refined_faces,euler,singular_nodes,arcs,log
back,154,71532,700,0,,back_buckle=700,700,0,0,0,back-census.log
back,160,76348,700,0,,back_buckle=700,700,0,0,0,back-census.log
gorget,337,36600,1536,0,,gorget_lame=1536,1536,0,0,0,gorget-census.log
gorget,338,38136,1536,0,,gorget_rope=1536,1536,0,0,0,gorget-census.log
gorget,350,40376,1536,0,,gorget_lame=1536,1536,0,0,0,gorget-census.log
gorget,351,41912,1536,0,,gorget_rope=1536,1536,0,0,0,gorget-census.log
gorget,362,44088,1536,0,,gorget_lame=1536,1536,0,0,0,gorget-census.log
gorget,363,45624,1536,0,,gorget_rope=1536,1536,0,0,0,gorget-census.log
vambraces,3,9976,1024,0,,vambrace_upper_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,4,11000,1024,0,,vambrace_upper_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,25,37136,1536,0,,"couter_lame=1536, couter_lame_above=1536",1536,0,0,0,vambraces-census.log
vambraces,26,38672,1024,0,,"couter_lame_above=1024, couter_rope=1024",1024,0,0,0,vambraces-census.log
vambraces,27,39696,1024,0,,"couter_lame_above=1024, couter_rope=1024",1024,0,0,0,vambraces-census.log
vambraces,36,57024,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,37,58048,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,49,60664,2048,0,,vambrace_lower=2048,2048,0,0,0,vambraces-census.log
vambraces,50,62712,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,51,63736,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,54,74736,1024,0,,vambrace_upper_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,55,75760,1024,0,,vambrace_upper_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,76,101896,1536,0,,"couter_lame=1536, couter_lame_above=1536",1536,0,0,0,vambraces-census.log
vambraces,77,103432,1024,0,,"couter_lame_above=1024, couter_rope=1024",1024,0,0,0,vambraces-census.log
vambraces,78,104456,1024,0,,"couter_lame_above=1024, couter_rope=1024",1024,0,0,0,vambraces-census.log
vambraces,87,121784,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,88,122808,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,100,125424,2048,0,,vambrace_lower=2048,2048,0,0,0,vambraces-census.log
vambraces,101,127472,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
vambraces,102,128496,1024,0,,vambrace_lower_rope=1024,1024,0,0,0,vambraces-census.log
cuisses,111,35704,1408,0,,"cuisse_l=1408, poleyn_wing=1408",1408,0,0,0,cuisses-census.log
cuisses,252,79432,1408,0,,"cuisse_r=1408, poleyn_wing=1408",1408,0,0,0,cuisses-census.log
sabatons,1,0,1600,0,,"sabaton_cuff=1600, sabaton_l=1600",1600,0,0,0,sabatons-census.log
sabatons,2,1600,640,0,,"sabaton_cuff=640, sabaton_l=640",640,0,0,0,sabatons-census.log
sabatons,118,39580,1600,0,,"sabaton_cuff=1600, sabaton_r=1600",1600,0,0,0,sabatons-census.log
sabatons,119,41180,640,0,,"sabaton_cuff=640, sabaton_r=640",640,0,0,0,sabatons-census.log
besagew,1,0,58368,8,"1, 255, 63, 193, 65, 191, 127, 129",,,,,,besagew.log
besagew,3,60960,1152,6,"61098, 61101, 61389, 61386, 61674, 61677",,,,,,besagew.log
besagew,13,63516,58368,8,"63517, 63771, 63579, 63581, 63709, 63707, 63643, 63645",,,,,,besagew.log
besagew,15,124476,1152,6,"124614, 124617, 124902, 124905, 125190, 125193",,,,,,besagew.log
greaves,2,36860,2320,2,"37997, 38010",,,,,,greaves.log
greaves,3,39180,2320,4,"40316, 40319, 40331, 40328",,,,,,greaves.log
greaves,26,81960,2320,1,83681,,,,,,greaves.log
greaves,54,123208,2320,2,"124345, 124358",,,,,,greaves.log
greaves,55,125528,2320,4,"126664, 126679, 126676, 126667",,,,,,greaves.log
greaves,78,168308,2320,1,170029,,,,,,greaves.log
pauldrons,9,133184,16648,2,"144948, 144952",,,,,,pauldrons.log
pauldrons,18,283016,16648,2,"294780, 294784",,,,,,pauldrons.log
gauntlets,39,49016,10000,2,"53931, 58610",,,,,,gauntlets.log
gauntlets,42,59352,10000,2,"64267, 68946",,,,,,gauntlets.log
gauntlets,45,69688,10000,2,"74603, 79282",,,,,,gauntlets.log
gauntlets,48,80024,10000,2,"84939, 89618",,,,,,gauntlets.log
gauntlets,51,90360,10000,2,"95275, 99954",,,,,,gauntlets.log
gauntlets,54,100696,10000,2,"105611, 110290",,,,,,gauntlets.log
gauntlets,57,111032,10000,2,"115947, 120626",,,,,,gauntlets.log
gauntlets,60,121368,10000,2,"126283, 130962",,,,,,gauntlets.log
gauntlets,63,131704,10000,2,"136619, 141298",,,,,,gauntlets.log
gauntlets,66,142040,10000,4,"146945, 146955, 151624, 151634",,,,,,gauntlets.log
gauntlets,69,152376,10000,6,"157281, 157291, 157295, 161960, 161970, 161974",,,,,,gauntlets.log
gauntlets,72,162712,10000,2,"167627, 172306",,,,,,gauntlets.log
gauntlets,75,173048,10000,2,"177963, 182642",,,,,,gauntlets.log
gauntlets,90,202876,56768,5,"231353, 231754, 231787, 231591, 235215",,,,,,gauntlets.log
gauntlets,129,308660,10000,2,"313575, 318254",,,,,,gauntlets.log
gauntlets,132,318996,10000,2,"323911, 328590",,,,,,gauntlets.log
gauntlets,135,329332,10000,2,"334247, 338926",,,,,,gauntlets.log
gauntlets,138,339668,10000,2,"344583, 349262",,,,,,gauntlets.log
gauntlets,141,350004,10000,2,"354919, 359598",,,,,,gauntlets.log
gauntlets,144,360340,10000,2,"365255, 369934",,,,,,gauntlets.log
gauntlets,147,370676,10000,2,"375591, 380270",,,,,,gauntlets.log
gauntlets,150,381012,10000,2,"385927, 390606",,,,,,gauntlets.log
gauntlets,153,391348,10000,2,"396263, 400942",,,,,,gauntlets.log
gauntlets,156,401684,10000,4,"406589, 406599, 411268, 411278",,,,,,gauntlets.log
gauntlets,159,412020,10000,6,"416925, 416935, 416939, 421604, 421614, 421618",,,,,,gauntlets.log
gauntlets,162,422356,10000,2,"427271, 431950",,,,,,gauntlets.log
gauntlets,165,432692,10000,2,"437607, 442286",,,,,,gauntlets.log
gauntlets,180,462520,56768,5,"490997, 491398, 491431, 491235, 494859",,,,,,gauntlets.log
gauntlets-grip,39,49016,10000,2,"53931, 58610",,,,,,gauntlets-grip.log
gauntlets-grip,42,59352,10000,2,"64267, 68946",,,,,,gauntlets-grip.log
gauntlets-grip,45,69688,10000,2,"74603, 79282",,,,,,gauntlets-grip.log
gauntlets-grip,48,80024,10000,2,"84939, 89618",,,,,,gauntlets-grip.log
gauntlets-grip,51,90360,10000,2,"95275, 99954",,,,,,gauntlets-grip.log
gauntlets-grip,54,100696,10000,2,"105611, 110290",,,,,,gauntlets-grip.log
gauntlets-grip,57,111032,10000,2,"115947, 120626",,,,,,gauntlets-grip.log
gauntlets-grip,60,121368,10000,2,"126283, 130962",,,,,,gauntlets-grip.log
gauntlets-grip,63,131704,10000,2,"136619, 141298",,,,,,gauntlets-grip.log
gauntlets-grip,66,142040,10000,4,"146945, 146955, 151624, 151634",,,,,,gauntlets-grip.log
gauntlets-grip,69,152376,10000,6,"157281, 157291, 157295, 161960, 161970, 161974",,,,,,gauntlets-grip.log
gauntlets-grip,72,162712,10000,2,"167627, 172306",,,,,,gauntlets-grip.log
gauntlets-grip,75,173048,10000,2,"177963, 182642",,,,,,gauntlets-grip.log
gauntlets-grip,90,202876,56768,5,"231353, 231754, 231787, 231591, 235215",,,,,,gauntlets-grip.log
gauntlets-grip,129,308660,10000,2,"313575, 318254",,,,,,gauntlets-grip.log
gauntlets-grip,132,318996,10000,2,"323911, 328590",,,,,,gauntlets-grip.log
gauntlets-grip,135,329332,10000,2,"334247, 338926",,,,,,gauntlets-grip.log
gauntlets-grip,138,339668,10000,2,"344583, 349262",,,,,,gauntlets-grip.log
gauntlets-grip,141,350004,10000,2,"354919, 359598",,,,,,gauntlets-grip.log
gauntlets-grip,147,370676,10000,2,"375591, 380270",,,,,,gauntlets-grip.log
gauntlets-grip,150,381012,10000,2,"385927, 390606",,,,,,gauntlets-grip.log
gauntlets-grip,153,391348,10000,2,"396263, 400942",,,,,,gauntlets-grip.log
gauntlets-grip,156,401684,10000,4,"406589, 406599, 411268, 411278",,,,,,gauntlets-grip.log
gauntlets-grip,159,412020,10000,4,"416925, 416935, 421604, 421614",,,,,,gauntlets-grip.log
gauntlets-grip,162,422356,10000,2,"427271, 431950",,,,,,gauntlets-grip.log
gauntlets-grip,165,432692,10000,2,"437607, 442286",,,,,,gauntlets-grip.log
gauntlets-grip,180,462520,57744,3,"476816, 486672, 519295",,,,,,gauntlets-grip.log
```

### probes.csv

```csv
experiment,folded_faces,setup_s,log
besagew-blank,12,0.541,probes/besagew-blank/run.log
besagew-curl,547,0.599,probes/besagew-curl/run.log
besagew-less,0,0.761,probes/besagew-less/run.log
besagew-less2,0,0.622,probes/besagew-less2/run.log
besagew-ridge,28,0.647,probes/besagew-ridge/run.log
besagew-thinrim,16,0.576,probes/besagew-thinrim/run.log
besagew-trim,12,0.600,probes/besagew-trim/run.log
besagew-untwisted,28,0.614,probes/besagew-untwisted/run.log
gauntlets-bead,14,2.950,probes/gauntlets-bead/run.log
gauntlets-blank,10,2.864,probes/gauntlets-blank/run.log
gauntlets-grip-hem,8,2.825,probes/gauntlets-grip-hem/run.log
gauntlets-grip-nohem,0,2.636,probes/gauntlets-grip-nohem/run.log
gauntlets-grip-partial,0,2.703,probes/gauntlets-grip-partial/run.log
gauntlets-grip-slight,0,2.674,probes/gauntlets-grip-slight/run.log
gauntlets-hem,10,3.080,probes/gauntlets-hem/run.log
gauntlets-nohem,0,2.494,probes/gauntlets-nohem/run.log
gauntlets-partial,0,2.612,probes/gauntlets-partial/run.log
gauntlets-prequilt,74,2.810,probes/gauntlets-prequilt/run.log
gauntlets-presmooth,64,2.363,probes/gauntlets-presmooth/run.log
gauntlets-preunion,64,1.689,probes/gauntlets-preunion/run.log
gauntlets-slight,0,2.767,probes/gauntlets-slight/run.log
gauntlets-spine,74,3.298,probes/gauntlets-spine/run.log
greaves-medium,4,0.795,probes/greaves-medium/run.log
greaves-prefit,12,0.685,probes/greaves-prefit/run.log
greaves-preshape,8,0.628,probes/greaves-preshape/run.log
greaves-thinroll,0,0.755,probes/greaves-thinroll/run.log
pauldrons-back,4,1.786,probes/pauldrons-back/run.log
pauldrons-front,4,1.737,probes/pauldrons-front/run.log
pauldrons-nobead,4,1.734,probes/pauldrons-nobead/run.log
pauldrons-norivet,0,1.790,probes/pauldrons-norivet/run.log
pauldrons-rounded,2,1.788,probes/pauldrons-rounded/run.log
pauldrons-shallow,0,1.734,probes/pauldrons-shallow/run.log
pauldrons-smooth,0,1.713,probes/pauldrons-smooth/run.log
pauldrons-softer,2,1.869,probes/pauldrons-softer/run.log
pauldrons-surface,0,1.506,probes/pauldrons-surface/run.log
pauldrons-thin,0,1.712,probes/pauldrons-thin/run.log
pauldrons-top,0,1.745,probes/pauldrons-top/run.log
pauldrons-wider,2,1.740,probes/pauldrons-wider/run.log
```
