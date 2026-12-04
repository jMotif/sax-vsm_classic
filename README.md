# SAX-VSM — interpretable time series classification

[![build](https://github.com/jMotif/sax-vsm_classic/actions/workflows/maven.yml/badge.svg)](https://github.com/jMotif/sax-vsm_classic/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/net.seninp/sax-vsm)](https://central.sonatype.com/artifact/net.seninp/sax-vsm)
[![coverage](https://codecov.io/github/jMotif/sax-vsm_classic/graph/badge.svg?branch=master)](https://codecov.io/github/jMotif/sax-vsm_classic?branch=master)
[![License](https://img.shields.io/github/license/jMotif/sax-vsm_classic)](LICENSE.txt)

SAX-VSM is a Java implementation of the time series classifier from our ICDM 2013
paper: it discretizes series with sliding-window SAX, weights the resulting words
with tf·idf, and classifies by cosine similarity to one vector per class. The
library also includes a DiRect sampler for choosing the SAX parameters, a pattern
explorer that shows which subsequences drive a decision, and k-means and
hierarchical clustering on per-series tf·idf vectors. The
[project site](https://jmotif.github.io/sax-vsm_site/) has an algorithm primer. The
code is released under GPL-2.0.

**Also in:** Java ([SAX](https://github.com/jMotif/SAX)) · R ([jmotif](https://cran.r-project.org/package=jmotif)) · Python ([saxpy](https://pypi.org/project/saxpy/)) — related: [GI](https://github.com/jMotif/GI), [GrammarViz](https://github.com/GrammarViz2/grammarviz2_src), [conformance tests](https://github.com/jMotif/jmotif-conformance)

## Install

From Maven Central (also on [GitHub Packages](https://github.com/jMotif/sax-vsm_classic/packages)):

```xml
<dependency>
  <groupId>net.seninp</groupId>
  <artifactId>sax-vsm</artifactId>
  <version>2.1.2</version>
</dependency>
```

Gradle: `implementation("net.seninp:sax-vsm:2.1.2")`

Requires Java 21 or newer. sax-vsm 2.1.2 depends on jmotif-sax 2.0.3.

## In a nutshell

The algorithm has two steps, training and classification.

For training, each labeled time series is discretized with [SAX](https://jmotif.github.io/sax-vsm_site/algorithm/sax/) via a sliding window, and the words of all series in a class go into one "bag of words" per class. [tf·idf](https://en.wikipedia.org/wiki/Tf%E2%80%93idf) weighting turns the bags into one vector per class. Each element of a vector is a discretized fragment of the input series, weighted by how characteristic it is of that class.

For classification, an unlabeled series is discretized with the same sliding-window SAX transform and turned into a term frequency vector. The series is assigned to the class whose vector has the largest cosine similarity with it. In SMART notation this is the [ltc.nnn](https://nlp.stanford.edu/IR-book/html/htmledition/document-and-query-weighting-schemes-1.html) scheme.

Because one can see which patterns have the highest weights after training, and which contribute most to a cosine similarity value, the training and classification results can be interpreted directly.

The whole process is illustrated below:

![SAX-VSM in a nutshell](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/inanutshell.png)

## Building

The code is written in Java and builds with Maven. The `single` profile also assembles a fat jar:

	$ mvn -P single -DskipTests package
	[INFO] Scanning for projects...
	[INFO]
	[INFO] -------------------------< net.seninp:sax-vsm >-------------------------
	[INFO] Building sax-vsm 2.1.2
	[INFO] --------------------------------[ jar ]---------------------------------
	...
	[INFO] Building jar: .../target/sax-vsm-2.1.2.jar
	...
	[INFO] Building jar: .../target/sax-vsm-2.1.2-jar-with-dependencies.jar
	[INFO] ------------------------------------------------------------------------
	[INFO] BUILD SUCCESS
	[INFO] ------------------------------------------------------------------------

Drop `-DskipTests` to run the test suite as part of the build. The build produces the
thin `target/sax-vsm-2.1.2.jar` and the self-contained
`target/sax-vsm-2.1.2-jar-with-dependencies.jar` used in the examples below. The
examples use the Gun_Point and CBF datasets bundled under `src/resources/data/`.

## Running the classifier

Class `net.seninp.jmotif.SAXVSMClassifier` runs from the command line; without parameters it prints usage help. The options are `-train`, `-test`, `-w`/`--window_size` (default 30), `-p`/`--word_size` (default 4), `-a`/`--alphabet_size` (default 3), `--strategy`, one of `NONE`, `EXACT`, `MINDIST` (default `EXACT`), and `--threshold` (default 0.01). A run on the Gun_Point dataset:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.SAXVSMClassifier \
	  -train src/resources/data/Gun_Point/Gun_Point_TRAIN -test src/resources/data/Gun_Point/Gun_Point_TEST \
	  -w 33 -p 17 -a 15
	15:03:44.144 [main] INFO net.seninp.jmotif.SAXVSMClassifier -- trainData classes: 2, series length: 150
	15:03:44.167 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  training class: 1 series: 24
	15:03:44.167 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  training class: 2 series: 26
	15:03:44.263 [main] INFO net.seninp.jmotif.SAXVSMClassifier -- testData classes: 2, series length: 150
	15:03:44.265 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  test class: 1 series: 76
	15:03:44.265 [main] INFO net.seninp.jmotif.SAXVSMClassifier --  test class: 2 series: 74
	classification results: strategy EXACT, window 33, PAA 17, alphabet 15,  accuracy 0.98667,  error 0.01333

The log lines go through SLF4J (Logback); the final `classification results:` line is
plain stdout.

Releases before 2.0 reported `accuracy 1.00, error 0.00` at `-w 33 -p 17 -a 15`. With
the `jmotif-sax` 2.0.x SAX layer and the `log1p` tf·idf weighting (see
[Cross-implementation alignment](#cross-implementation-alignment)) the same point
misclassifies two of the 150 test series. The DiRect sampler's `NONE` strategy lands
on the same point and error (see [Running the parameter sampler](#running-the-parameter-sampler-optimizer)).
On CBF,
`-train src/resources/data/cbf/CBF_TRAIN -test src/resources/data/cbf/CBF_TEST -w 60 -p 8 -a 6`
reports `accuracy 1.00, error 0.00`.

## Running the parameter sampler (optimizer)

The first step of the algorithm, SAX discretization, needs three parameters: the sliding window size, the PAA size, and the alphabet size. Good values are hard to pick by hand, so we use the Dividing Rectangles (DiRect) optimization scheme to search for them.

The DiRect sampler, `net.seninp.jmotif.direct.SAXVSMDirectSampler`, is the main class of the fat jar, so `java -jar` runs it. The options are `-wmin`/`-wmax` (default 10/100), `-pmin`/`-pmax` (default 3/10), `-amin`/`-amax` (default 3/5), `--threshold` (default 0.01), `--hold_out` (default 1), `-i`/`--iter` (default 1), and `-b`/`--break` (default 0.001). The series in Gun_Point have length 150, so the run below searches window sizes 10–150, PAA sizes 5–75, and alphabet sizes 2–18:

	$ java -jar target/sax-vsm-2.1.2-jar-with-dependencies.jar \
	  -train src/resources/data/Gun_Point/Gun_Point_TRAIN -test src/resources/data/Gun_Point/Gun_Point_TEST \
	  -wmin 10 -wmax 150 -pmin 5 -pmax 75 -amin 2 -amax 18 --hold_out 1 -i 3

The run takes a few seconds. The fat jar logs at INFO; to see the cross-validation's
`DEBUG` lines, run it with `-Dlogback.configurationFile=<your logback.xml>`. In this excerpt
the log prefix (`HH:MM:SS.mmm [main] INFO net.seninp.jmotif.direct.SAXVSMDirectSampler -- `)
is trimmed:

	SAX-VSM DiRect Sampler
	parameters:
	  train data: src/resources/data/Gun_Point/Gun_Point_TRAIN
	  test data: src/resources/data/Gun_Point/Gun_Point_TEST
	  SAX sliding window sizes: [10 - 150]
	  SAX PAA sizes: [5 - 75]
	  SAX alphabet sizes: [2 - 18]
	  SAX normalization threshold: 0.01
	  CV hold out: 1
	  max Iterations: 3
	  Iteration halt threshold: 0.001
	trainData classes: 2, series length: 150
	 training class: 1 series: 24
	 training class: 2 series: 26
	testData classes: 2, series length: 150
	 test class: 1 series: 76
	 test class: 2 series: 74
	running sampling for MINDIST strategy...
	iteration: 0, minimal value 0.16 at 80, 40, 10
	@0.86	126.66666666666666	40.0	10.0
	@1.0	33.333333333333336	40.0	10.0
	...
	iteration: 3, minimal value 0.02 at 33, 17, 15
	MAX allowed iterations num reached
	min CV error 0.02 reached at [33, 17, 15], will use Params [windowSize=33, paaSize=17, alphabetSize=15, nThreshold=0.01, nrStrategy=MINDIST, cvError=0.02]
	running sampling for EXACT strategy...
	...
	min CV error 0.00 reached at [80, 40, 10], [33, 17, 10], will use Params [windowSize=33, paaSize=17, alphabetSize=10, nThreshold=0.01, nrStrategy=EXACT, cvError=0.0]
	running sampling for NONE strategy...
	...
	min CV error 0.00 reached at [80, 40, 10], [33, 17, 15], will use Params [windowSize=33, paaSize=17, alphabetSize=15, nThreshold=0.01, nrStrategy=NONE, cvError=0.0]
	classification results: error 0.06, params: strategy MINDIST, window 33, PAA 17, alphabet 15, ( CV error 0.02)
	#src/resources/data/Gun_Point/Gun_Point_TRAIN, 0.06, MINDIST, 33, 17, 15, 0.02
	classification results: error 0.02667, params: strategy EXACT, window 33, PAA 17, alphabet 10, ( CV error 0.00)
	#src/resources/data/Gun_Point/Gun_Point_TRAIN, 0.02667, EXACT, 33, 17, 10, 0.00
	classification results: error 0.01333, params: strategy NONE, window 33, PAA 17, alphabet 15, ( CV error 0.00)
	#src/resources/data/Gun_Point/Gun_Point_TRAIN, 0.01333, NONE, 33, 17, 15, 0.00
	all done in # 6839 ms; that is 0d0h0m6s839ms

The sampler runs once per numerosity reduction strategy (`MINDIST`, `EXACT`, `NONE`).
Each evaluated point is logged as `@<CV error>\t<window>\t<PAA>\t<alphabet>`, and each
iteration prints an `iteration: N, minimal value ... at w, p, a` summary. After the
three searches, the sampler classifies the test data with each strategy's best
parameters; the `#`-prefixed lines repeat those results as comma-separated values.
When several parameter sets tie at the minimal CV error (here `[80, 40, 10]` and
`[33, 17, 15]` for `NONE`), the sampler picks the one with the smallest sliding window.
The `NONE` optimum `[33, 17, 15]` gives `error 0.01333`, the same as the classifier run
above.

As shown in our paper, DiRect is much faster than a grid search. The illustration below shows DiRect-driven parameter optimization for the SyntheticControl dataset. The left panel shows all points DiRect sampled in the `PAA ∗ Window ∗ Alphabet` space: red points have high cross-validation error and green points low. The green points concentrate at W=42, where the optimum is. The middle panel shows the classification error heat map from a complete scan of all **432** points of the hypercube slice at W=42. The right panel shows the same slice when DiRect drives the search: it found the optimum (P=8, A=4) after sampling **43** points, a 10x speed-up for this densely sampled slice.

![An example of the DiRect sampler run](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/direct_sampling.png)

## Interpretable classification

Class `net.seninp.jmotif.direct.SAXVSMPatternExplorer` prints the five highest-weighted patterns of each class, the training series that contain them with a per-point weight "heat" vector, and the test series misclassified at the given parameters. It takes positional arguments: training file, test file, window size, PAA size, alphabet size, and strategy:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.direct.SAXVSMPatternExplorer \
	  src/resources/data/Gun_Point/Gun_Point_TRAIN src/resources/data/Gun_Point/Gun_Point_TEST 33 17 15 EXACT
	...
	Class key: 1
	"mmmmmmlkigedcbbbb", 0.07139109545383755
	"nnnnmljhfedcccccc", 0.06855348272682622
	"mmmmmmmlkigecbbaa", 0.06541664738805206
	"aaabdfiklllllllll", 0.06190996382402191
	"oonnmkigeddcccccc", 0.06190996382402191
	Class key: 2
	"aaabcfiklllllllll", 0.07584953814054989
	"cccccccdgjlmnnnnn", 0.06809101915593377
	"cccccccdfilmnnnnn", 0.06809101915593377
	"cccccccdehkmnnnnn", 0.06497534498963936
	"dddddddddegjmnooo", 0.06497534498963936
	...

The R script `src/resources/RCode/best_words_heat.R` plots such patterns. Here is an example for the Gun_Point data:

![An example of class-characteristic patterns localization in Gun/Point data](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/gun_point_heat.png)

The highlighted ranges match distinctive class features: class Gun is characterized most by the articulated movements for prop retrieval and aiming, and class Point by the "overshoot" phenomenon and a simpler movement before aiming.

## Unsupervised clustering

Classification merges all training series of a class into **one bag per class**. Clustering uses the same tf·idf geometry but builds **one vector per series** (labeled `class:index`) and groups the vectors with k-means or hierarchical clustering. The entry point is [`SAXVSMClustering`](src/main/java/net/seninp/jmotif/cluster/SAXVSMClustering.java) in package `net.seninp.jmotif.cluster`.

![CBF clustering overview](src/resources/assets/cbf_clustering_overview.png)

*Figure: CBF train sample (30 series) — single-linkage dendrogram on per-series tf·idf vectors (top) and the three canonical shapes (bottom). Generated with [`cbf_clustering_plots.R`](src/resources/RCode/cbf_clustering_plots.R).*

**Clustering purity** (the fraction of series whose true class matches the plurality label of their cluster) on the bundled UCR train sets, at the SAX parameters used in [Running the classifier](#running-the-classifier):

| Dataset | Train series | *k* | Classifier test error | k-means purity | HC single purity (*k*-cut) |
|---------|:------------:|:---:|----------------------:|---------------:|---------------------------:|
| CBF | 30 | 3 | **0.00** (900 test) | **0.90** (furthest-first, seed 2) | **1.00** |
| Gun_Point | 50 | 2 | **0.0133** (150 test) | **0.86** (furthest-first, seed 21) | 0.52–0.56 (root cut)* |

\*Gun_Point does not split cleanly at the dendrogram root; use k-means or a [`Dendrogram.partition(k)`](src/main/java/net/seninp/jmotif/cluster/Dendrogram.java) cut rather than the top merge alone. CBF makes the better clustering demo: its three shapes separate almost perfectly in tf·idf space, as the 100% classifier accuracy on the full test set suggests.

**Java example** (data under `src/resources/data/cbf/`):

```java
import java.util.List;
import java.util.Map;
import net.seninp.jmotif.cluster.*;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.text.Params;
import net.seninp.util.UCRUtils;

Map<String, List<double[]>> train =
    UCRUtils.readUCRData("src/resources/data/cbf/CBF_TRAIN");
Params params = new Params(60, 8, 6, 0.01, NumerosityReductionStrategy.EXACT);

Map<String, Map<String, Double>> tfidf = SAXVSMClustering.seriesTfidf(train, params);
Map<String, String> labels = SAXVSMClustering.seriesLabels(train);

// k-means (golden test: purity 0.90)
ClusterAssignments km =
    SAXVSMClustering.kMeans(tfidf, 3, KMeansInit.FURTHEST_FIRST, 2L);
double kmPurity = km.labelPurity(labels);

// hierarchical clustering + greedy 3-way cut (golden test: purity 1.00)
Dendrogram tree = SAXVSMClustering.hierarchical(tfidf, Linkage.SINGLE);
ClusterAssignments hc = tree.partition(3);
double hcPurity = hc.labelPurity(labels);
```

The golden tests are in [`TestSAXVSMClustering`](src/test/java/net/seninp/jmotif/cluster/TestSAXVSMClustering.java). To redraw the figure, run the R script from its own directory (it reads `../data/cbf/CBF_TRAIN` and writes the PNGs to `src/resources/assets/`); it needs the R packages `jmotif`, `ggplot2`, `scales`, `gridExtra`, `ggdendro`, and `Cairo`:

	$ cd src/resources/RCode && Rscript cbf_clustering_plots.R

**Command-line clustering.** Class [`SAXVSMClusteringCLI`](src/main/java/net/seninp/jmotif/cluster/SAXVSMClusteringCLI.java) prints usage when run without parameters. Its options are the classifier's SAX options plus `-train`, `-k` (default 3), `-m`/`--method` (`kmeans` or `hierarchical`), `--linkage` (`single` or `complete`), `--init` (`random` or `furthest_first`), `--seed`, and an optional `--newick_out` file. k-means on the CBF train set:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.cluster.SAXVSMClusteringCLI \
	  -train src/resources/data/cbf/CBF_TRAIN -k 3 -w 60 -p 8 -a 6 --init furthest_first --seed 2
	...
	clustering results: method kmeans, strategy EXACT, window 60, PAA 8, alphabet 6, k 3, init furthest_first, seed 2, purity 0.90
	  cluster 0 (n=7): {2=1, 3=6}
	  cluster 1 (n=12): {1=10, 3=2}
	  cluster 2 (n=11): {2=11}

Single-linkage hierarchical clustering with a 3-way partition:

	$ java -cp "target/sax-vsm-2.1.2-jar-with-dependencies.jar" net.seninp.jmotif.cluster.SAXVSMClusteringCLI \
	  -train src/resources/data/cbf/CBF_TRAIN -k 3 -m hierarchical --linkage single -w 60 -p 8 -a 6
	...
	clustering results: method hierarchical, strategy EXACT, window 60, PAA 8, alphabet 6, k 3, linkage single, purity 1.00
	  cluster 0 (n=8): {3=8}
	  cluster 1 (n=12): {2=12}
	  cluster 2 (n=10): {1=10}
	newick: (((((3:5:0.4611168962,3:1:0.4611168962):0.4648640026, ...

The lines elided with `...` are SLF4J log lines; the `clustering results:` line, the per-cluster class counts, and the `newick:` line are plain stdout.

## Notes

To validate the best parameters on the test data, the sampler picks the parameter set with the shortest sliding window. You may prefer another tie-break, for example the point whose neighborhood has the highest density of sampled points.

The code implements five ways to compute TF (term frequency). The `log1p` variant (first line) is the default and the one aligned with saxpy and jmotif-R:

	double tfValue = Math.log(1.0D + Integer.valueOf(wordInBagFrequency).doubleValue());
	// double tfValue = 1.0D + Math.log(Integer.valueOf(wordInBagFrequency).doubleValue());
	// double tfValue = normalizedTF(bag, word.getKey());
	// double tfValue = augmentedTF(bag, word.getKey());
	// double tfValue = logAveTF(bag, word.getKey());

On many datasets these give quite different accuracy.

The normalization threshold used in SAX discretization is another important hidden parameter. Changing it from 0.001 to 0.01 may change the classification accuracy considerably on datasets whose signal standard deviation is small, such as Beef.

The cosine similarity of a series may come out the same for all classes. The current implementation counts that as a misclassification; you may prefer to assign the series to one of the classes at random.

## The classification accuracy table

The table below was produced in automated mode with DiRect-driven parameter optimization. When several parameter combinations reach the same minimal CV error, the sampler picks the set with the smallest sliding window.

**Archival only (pre-2.0.0):** the SAX-VSM column was produced with the earlier SMART
tf·idf scheme (`1 + ln(tf)` / `log10`) and the pre-alignment SAX layer; do not treat it
as current regression data. Spot checks with 2.1.1 on the bundled UCR sets: Gun_Point at
`-w 33 -p 17 -a 15` gives error **0.01333** and CBF at `-w 60 -p 8 -a 6` gives error
**0.00** (see [Running the classifier](#running-the-classifier)). Cross-language checks
for those operating points live in
[jmotif-conformance](https://github.com/jMotif/jmotif-conformance).

| Dataset                 | Classes |  Length | Euclidean 1NN | DTW 1NN | SAX-VSM |
|-------------------------|:-------:|:-------:|--------------:|--------:|--------:|
| 50words                     | 50      | 270     | 0.3692        | **0.3099**   | 0.3736  |
| Adiac                       | 37      | 176     | **0.3887**        | 0.396    | 0.4169  |
| Arrowhead                   | 3       | 495-625 | 0.5029        | 0.5314   | **0.3429**  |
| ARSim                       | 2       | 500     | 0.4890        | **0.4035**   | 0.4405  |
| Beef                        | 5       | 470     | 0.4667        | 0.5000   | **0.2333**  |
| CBF                         | 3       | 128     | 0.1478        | **0.0033**   | 0.0044  |
| ChlorineConcentration       | 3       | 166     | 0.3500        | 0.3516   | **0.3354**  |
| CinC_ECG_torso              | 4       | 1,639   | **0.1029**        | 0.3493   | 0.2913  |
| Coffee                      | 2       | 286     | 0.2500        | 0.1786   | **0.0000**  |
| Cricket                     | 2       | 308     | 0.0510        | **0.0102**   | 0.0910  |
| Cricket_X                   | 12      | 300     | 0.4256        | **0.2231**   | 0.3077  |
| Cricket_Y                   | 12      | 300     | 0.3564        | **0.2077**   | 0.3180  |
| Cricket_Z                   | 12      | 300     | 0.3795        | **0.2077**   | 0.2974  |
| DiatomSizeReduction         | 4       | 345     | 0.0654        | **0.0327**   | 0.1209  |
| Earthquakes                 | 2       | 512     | 0.3022        | 0.295    | **0.2518**  |
| ECG200                      | 2       | 96      | **0.1200**        | 0.2300   | 0.1400  |
| ECGFiveDays                 | 2       | 136     | 0.2033        | 0.2323   | **0.0012**  |
| ElectricDevices             | 7       | 96      | 0.4559        | **0.3298**   | 0.3739  |
| FaceAll                     | 14      | 131     | 0.2864        | **0.1923**   | 0.2450  |
| FaceFour                    | 4       | 350     | 0.2159        | 0.1705   | **0.11364** |
| FacesUCR                    | 14      | 131     | 0.2307        | **0.0951**   | 0.1088  |
| Fish                        | 7       | 463     | 0.2171        | 0.1657   | **0.0171**  |
| FordA                       | 2       | 500     | 0.3136        | 0.2758   | **0.18561** |
| FordB                       | 2       | 500     | 0.4037        | 0.3407   | 0.3309  |
| GunPoint                    | 2       | 150     | 0.0867        | 0.0933   | **0.0133**  |
| HandOutlines                | 2       | 2,709   | 0.1378        | 0.1189   | **0.0703**  |
| Haptics                     | 5       | 1,092   | 0.6299        | 0.6234   | **0.5844**  |
| InlineSkate                 | 7       | 1,882   | 0.6582        | 0.6164   | **0.5927**  |
| ItalyPowerDemand            | 2       | 24      | **0.0447**        | 0.0496   | 0.0894  |
| Lighting2                   | 2       | 637     | 0.2459        | **0.1311**   | 0.2131  |
| Lighting7                   | 7       | 319     | 0.4247        | **0.2740**   | 0.3973  |
| MALLAT                      | 8       | 1,024   | 0.0857        | **0.0661**   | 0.1992  |
| Mallet                      | 8       | 256     | 0.0346        | **0.0236**   | 0.0351  |
| MedicalImages               | 10      | 99      | 0.3158        | **0.2632**   | 0.5158  |
| MoteStrain                  | 2       | 84      | **0.1214**        | 0.1653   | 0.1246  |
| NonInvasiveFetalECG_Thorax1 | 42      | 750     | **0.1710**        | 0.2097   | 0.2921  |
| OliveOil                    | 4       | 570     | **0.1333**        | **0.1333**   | **0.1333**  |
| OSULeaf                     | 6       | 427     | 0.4835        | 0.4091   | **0.0744**  |
| Passgraph                   | 2       | 364     | 0.3740        | **0.2901**   | 0.3053  |
| Shield                      | 3       | 1,179   | 0.1395        | 0.1395   | **0.1085**  |
| SonyAIBORobotSurface        | 2       | 70      | 0.3045        | **0.2745**   | 0.3062  |
| SonyAIBORobotSurfaceII      | 2       | 65      | 0.1406        | 0.1689   | **0.08919**  |
| StarLightCurves             | 3       | 1,024   | 0.1512        | 0.2080   | **0.0772** |
| SwedishLeaf                 | 15      | 129     | 0.2112        | **0.0503**   | 0.2784  |
| Symbols                     | 6       | 398     | 0.1005        | **0.0067**   | 0.1085  |
| SyntheticControl            | 6       | 60      | 0.1200        | **0.0000**   | 0.0167  |
| Trace                       | 4       | 275     | 0.2400        | **0.0000**   | **0.0000**  |
| Two_Patterns                | 4       | 128     | 0.0933        | 0.0957   | **0.0040**  |
| TwoLeadECG                  | 2       | 82      | 0.2529        | 0.0957   | **0.0141**  |
| uWaveGestureLibrary_X       | 8       | 315     | **0.260748**      | 0.272473 | 0.3230  |
| uWaveGestureLibrary_Y       | 8       | 315     | **0.338358**      | 0.365997 | 0.3638  |
| uWaveGestureLibrary_Z       | 8       | 315     | 0.350363      | **0.3417**   | 0.3565  |
| Wafer                       | 2       | 152     | 0.0045        | 0.0201   | **0.0010**  |
| WordsSynonyms               | 25      | 270     | 0.3824        | **0.3511**   | 0.4404  |
| Yoga                        | 2       | 426     | 0.1697        | 0.1637   | **0.1510**  |

## Cross-implementation alignment

This Java code, jmotif-R (R/C++), and saxpy (Python) are kept aligned. Since 2.1.0 the
build depends on the aligned `jmotif-sax` from Maven Central, so the SAX layer
(population-std z-normalization, fractional PAA, Gaussian breakpoints, a value on a
breakpoint maps to the symbol above) matches the other two to floating-point precision.
The tf·idf weight uses log1p term frequency, `ln(1 + tf)`, and a natural-log IDF,
`ln(N / df)`, as saxpy and jmotif-R do. Earlier versions used the SMART `1 + ln(tf)` /
`log10` scheme; a cross-implementation study on CBF, Gun_Point, Coffee, Beef, OSULeaf,
and Adiac found that `log1p` ties or beats it at the tuned operating point on every
dataset. The IDF base is a per-word constant factor that cancels in the cosine
similarity, so it changes only the printed weights, never a classification. The other
TF variants remain in the source (see [Notes](#notes)).

Cross-language checks for the shared SAX layer (discord search, sliding-window SAX,
RePair) and for SAX-VSM accuracy on CBF and Gun_Point live in
[jmotif-conformance](https://github.com/jMotif/jmotif-conformance).

## What's new

**2.1.2** (2026-12-04):

- Depends on jmotif-sax 2.0.3: HOT-SAX and brute-force discord search consider the last window, and HOT-SAX runs about 3× faster with the same results.
- Log messages spell "cross validation" and "parameters" correctly.
- Updated dependencies (SLF4J 2.0.20, Logback 1.6.8, JCommander 1.82) and build plugins.

**2.1.1** (2026-12-02), a bug-fix release:

- `KMeans` no longer crashes when a cluster empties; the cluster keeps its previous centroid.
- `KMeans` stops after 500 iterations; all-zero tf·idf vectors could previously loop forever.
- `TextProcessor.tfidfToTable` formats numbers with `Locale.US`, so decimal-comma locales no longer break its comma-separated output.

[CHANGELOG.md](CHANGELOG.md) lists every release, with dates, and the unreleased changes on master.

## References

[1] Lin, J., Keogh, E., Wei, L. and Lonardi, S., [*Experiencing SAX: a Novel Symbolic Representation of Time Series*](https://web.archive.org/web/2021/http://cs.gmu.edu/~jessica/SAX_DAMI_preprint.pdf). [DMKD Journal](https://doi.org/10.1007/s10618-007-0064-z), 2007.

[2] Salton, G., Wong, A., Yang., C., [*A vector space model for automatic indexing*](https://doi.org/10.1145/361219.361220). Commun. ACM 18, 11, 613–620, 1975.

[3] Jones, D. R., Perttunen, C. D., and Stuckman, B. E., [*Lipschitzian optimization without the Lipschitz constant*](https://doi.org/10.1007/BF00941892), Journal of Optimization Theory and Applications, vol. 79, no. 1, pp. 157–181, 1993.

[4] The DiRect implementation is partially based on [JCOOL](https://github.com/cvut/JCOOL).

## Citing this work

If you use SAX-VSM, please cite our paper:

Senin, Pavel and Malinchik, Sergey, [*SAX-VSM: Interpretable Time Series Classification Using SAX and Vector Space Model*](https://doi.org/10.1109/ICDM.2013.52), Data Mining (ICDM), 2013 IEEE 13th International Conference on, pp. 1175–1180, 7–10 Dec. 2013. [Preprint (PDF)](https://github.com/csdl/techreports/raw/master/techreports/2011/11-09/11-09.pdf). BibTeX: [`citation.bib`](citation.bib).

![Cite please!](https://raw.githubusercontent.com/jMotif/sax-vsm_classic/master/src/resources/assets/citation.jpg)

## Made with Aloha!
![Made with Aloha!](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/src/resources/assets/aloha.jpg)
