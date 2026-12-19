import json, os, re
import numpy as np
import pandas as pd
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.decomposition import TruncatedSVD
from sklearn.cluster import KMeans
from sklearn.preprocessing import normalize
from sklearn.metrics import silhouette_score, adjusted_rand_score, normalized_mutual_info_score
from sklearn.manifold import TSNE

BASE = r"F:\杨晓雯个人作品集"
OUT = os.path.join(BASE, "改进版", "P11_新闻文本聚类")
os.makedirs(OUT, exist_ok=True)
DATA = r"F:\自然语言处理作业\数据\news.csv"

df = pd.read_csv(DATA, encoding="utf-8-sig")
df = df.dropna(subset=["text"]).copy()
df["text"] = df["text"].astype(str)
texts = df["text"].tolist()
y = df["label"].tolist()
print("shape", df.shape, "labels", df["label"].value_counts().to_dict())

# Character n-grams avoid a hard dependency on jieba and keep Chinese word boundaries
# out of the feature-extraction failure mode. This is the only feature change vs. the
# original word-TF-IDF pipeline.
vec = TfidfVectorizer(
    analyzer="char_wb", ngram_range=(2, 4), max_features=30000,
    min_df=2, sublinear_tf=True,
)
X = vec.fit_transform(texts)
svd = TruncatedSVD(n_components=50, random_state=42)
Z = normalize(svd.fit_transform(X))
k = 6
km = KMeans(n_clusters=k, random_state=42, n_init=10)
cluster = km.fit_predict(Z)
sil = silhouette_score(Z, cluster)
ari = adjusted_rand_score(y, cluster)
nmi = normalized_mutual_info_score(y, cluster)
print("silhouette", round(sil, 4), "ARI", round(ari, 4), "NMI", round(nmi, 4))

# top char n-grams per cluster
terms = np.array(vec.get_feature_names_out())
top_terms = {}
for c in range(k):
    idx = cluster == c
    centroid = np.asarray(X[idx].mean(axis=0)).ravel()
    top = terms[np.argsort(centroid)[-12:][::-1]]
    top_terms[int(c)] = list(top)

# 2-D map for the report
tsne = TSNE(n_components=2, random_state=42, perplexity=30, learning_rate="auto", init="pca")
P = tsne.fit_transform(Z)
fig, ax = plt.subplots(figsize=(7.2, 5.6), dpi=160)
palette = ["#38bdf8", "#f59e0b", "#22c55e", "#a78bfa", "#f472b6", "#94a3b8"]
for c in range(k):
    ax.scatter(P[cluster == c, 0], P[cluster == c, 1], s=10, alpha=0.65,
               color=palette[c], label=f"cluster {c} (n={(cluster == c).sum()})")
ax.set_title(f"News clustering: silhouette={sil:.3f}, ARI={ari:.3f}")
ax.set_xlabel("t-SNE 1"); ax.set_ylabel("t-SNE 2")
ax.legend(fontsize=7, loc="best", frameon=False)
fig.tight_layout(); fig.savefig(os.path.join(OUT, "p11_news_tsne.png"), bbox_inches="tight"); plt.close(fig)

# confusion-like crosstab cluster x true label (not a classifier; for interpretation only)
ct = pd.crosstab(pd.Series(cluster, name="cluster"), pd.Series(y, name="true_label"))
ct.to_csv(os.path.join(OUT, "cluster_label_crosstab.csv"), encoding="utf-8-sig")
print(ct.to_string())

out = {
    "dataset": "F:\\自然语言处理作业\\数据\\news.csv (1,900 rows, 4 labels)",
    "method": "char_wb TF-IDF (2-4 grams, 30k features) + TruncatedSVD(50) + KMeans(k=6)",
    "n_samples": int(len(df)),
    "n_features": int(X.shape[1]),
    "silhouette": float(sil),
    "ari": float(ari),
    "nmi": float(nmi),
    "cluster_sizes": {str(i): int((cluster == i).sum()) for i in range(k)},
    "top_terms": top_terms,
    "original": {"silhouette": 0.0563, "ari": 0.4263, "k": 6},
    "delta": {"silhouette": float(sil - 0.0563), "ari": float(ari - 0.4263)},
}
with open(os.path.join(OUT, "result.json"), "w", encoding="utf-8") as f:
    json.dump(out, f, ensure_ascii=False, indent=2)
print(json.dumps(out, ensure_ascii=False, indent=2))
