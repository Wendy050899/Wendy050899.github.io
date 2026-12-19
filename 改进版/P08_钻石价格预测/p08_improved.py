import json, os, time
import numpy as np
import pandas as pd
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from sklearn.compose import ColumnTransformer
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder, StandardScaler
from sklearn.model_selection import train_test_split, cross_val_score
from sklearn.linear_model import LinearRegression, Ridge, Lasso
from sklearn.ensemble import RandomForestRegressor
from sklearn.metrics import mean_absolute_error, mean_squared_error, r2_score
from xgboost import XGBRegressor

BASE = r"F:\杨晓雯个人作品集"
DATA = os.path.join(BASE, ".work", "fix", "data", "diamonds.csv")
OUT = os.path.join(BASE, "改进版", "P08_钻石价格预测")
os.makedirs(OUT, exist_ok=True)

df = pd.read_csv(DATA)
if "Unnamed: 0" in df.columns:
    df = df.drop(columns=["Unnamed: 0"])
raw_n = len(df)
df = df[(df[["x", "y", "z"]] != 0).all(axis=1)]
df = df[(df["depth"] > 45) & (df["depth"] < 75)]
df = df[(df["table"] > 40) & (df["table"] < 80)]
df = df[df["y"] < 30]
df = df[(df["z"] > 2) & (df["z"] < 30)]
clean_n = len(df)
print("raw", raw_n, "clean", clean_n)

numeric = ["carat", "depth", "table", "x", "y", "z"]
categorical = ["cut", "color", "clarity"]
pre = ColumnTransformer([
    ("num", StandardScaler(), numeric),
    ("cat", OneHotEncoder(handle_unknown="ignore", sparse_output=False), categorical),
])
X = df[numeric + categorical]
y = df["price"]
X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.3, random_state=7)

models = {
    "LinearRegression": LinearRegression(),
    "Ridge": Ridge(),
    "Lasso": Lasso(max_iter=10000, alpha=1.0),
    "RFRegressor": RandomForestRegressor(random_state=7, n_jobs=1),
    "XGBRegressor": XGBRegressor(random_state=7, n_jobs=1, eval_metric="rmse"),
}
cv = {}
test = {}
for name, model in models.items():
    t0 = time.time()
    pipe = Pipeline([("pre", pre), ("model", model)])
    scores = cross_val_score(pipe, X_train, y_train, cv=5, scoring="neg_root_mean_squared_error", n_jobs=1)
    cv[name] = float(abs(scores.mean()))
    print(name, "CV RMSE", round(cv[name], 2))
    if name in ("RFRegressor", "XGBRegressor"):
        pipe.fit(X_train, y_train)
        pred = pipe.predict(X_test)
        test[name] = {
            "mae": float(mean_absolute_error(y_test, pred)),
            "mse": float(mean_squared_error(y_test, pred)),
            "rmse": float(np.sqrt(mean_squared_error(y_test, pred))),
            "r2": float(r2_score(y_test, pred)),
        }
        print(name, "TEST", test[name])
    print("elapsed", round(time.time() - t0, 1))

# feature importance from XGB one-hot pipeline
xgb_pipe = Pipeline([("pre", pre), ("model", models["XGBRegressor"])])
xgb_pipe.fit(X_train, y_train)
names = numeric + list(xgb_pipe.named_steps["pre"].named_transformers_["cat"].get_feature_names_out(categorical))
imp = xgb_pipe.named_steps["model"].feature_importances_
top = sorted(zip(names, imp), key=lambda z: z[1], reverse=True)[:12]

# chart: CV RMSE + test RF/XGB
fig, axes = plt.subplots(1, 2, figsize=(12, 4.6), dpi=160)
order = sorted(cv, key=cv.get)
axes[0].barh(order, [cv[k] for k in order], color=["#64748b", "#64748b", "#64748b", "#38bdf8", "#38bdf8"])
axes[0].invert_yaxis()
axes[0].set_title("5-fold CV RMSE (lower is better)")
axes[0].set_xlabel("RMSE")
for i, k in enumerate(order):
    axes[0].text(cv[k] + 10, i, f"{cv[k]:.1f}", va="center", fontsize=9)
names2 = ["RF test", "XGB test"]
vals = [test["RFRegressor"]["rmse"], test["XGBRegressor"]["rmse"]]
axes[1].bar(names2, vals, color=["#22c55e", "#f59e0b"], width=0.55)
axes[1].set_title("Test RMSE (same split)")
axes[1].set_ylabel("RMSE")
for i, v in enumerate(vals):
    axes[1].text(i, v + 8, f"{v:.1f}", ha="center", fontsize=10)
fig.suptitle("Diamonds: one-hot encoding + fair test comparison")
fig.tight_layout()
fig.savefig(os.path.join(OUT, "p08_result.png"), bbox_inches="tight")
plt.close(fig)

result = {
    "raw_rows": raw_n,
    "clean_rows": clean_n,
    "split": {"test_size": 0.3, "random_state": 7},
    "encoding": "OneHotEncoder(cut/color/clarity); StandardScaler(numeric)",
    "cv_rmse": cv,
    "test": test,
    "top_features": [{"name": n, "importance": round(float(v), 4)} for n, v in top],
}
with open(os.path.join(OUT, "result.json"), "w", encoding="utf-8") as f:
    json.dump(result, f, ensure_ascii=False, indent=2)
print(json.dumps(result, ensure_ascii=False, indent=2))
