"""P07 医保稽核：修复“先 SMOTE、后划分”的泄漏，并提供可复跑脚本。

用法：
    python improved_claim.py --data path/to/claim.csv
    python improved_claim.py --demo          # 仅验证流程，不产生项目指标

说明：原始 claim.csv 未随作品保留；--demo 使用合成数据做冒烟测试，
不能写入作品集作为项目结果。真实数据上的指标应以 --data 运行结果为准。
"""
import argparse, json, os, time
import numpy as np
import pandas as pd
from imblearn.over_sampling import SMOTE
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler
from sklearn.neighbors import KNeighborsClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.naive_bayes import BernoulliNB
from sklearn.tree import DecisionTreeClassifier
from sklearn.ensemble import RandomForestClassifier, AdaBoostClassifier
from sklearn.metrics import accuracy_score, recall_score, f1_score, roc_auc_score, confusion_matrix


def load_data(path):
    df = pd.read_csv(path)
    if "Class" not in df.columns:
        raise ValueError("claim.csv 缺少 Class 列")
    # 与原实验一致的标签约定：欺诈(1) -> -1，正常(0) -> 1
    y = df["Class"].map({1: -1, 0: 1}).astype(int)
    X = df.drop(columns=["Class"]).select_dtypes(include=[np.number])
    return X, y


def demo_data(n=600, seed=42):
    rng = np.random.default_rng(seed)
    X = rng.normal(size=(n, 8))
    logits = 0.9 * X[:, 0] - 0.7 * X[:, 1] + 0.5 * X[:, 2] + rng.normal(scale=0.6, size=n)
    y = np.where(logits > 0.35, -1, 1)  # 欺诈为少数类
    cols = [f"x{i}" for i in range(8)]
    return pd.DataFrame(X, columns=cols), pd.Series(y, name="Class")


def run(X, y, seed=42):
    # 关键修复：先分层划分，再只在训练集上 SMOTE；验证/测试集保持原始分布
    X_tr, X_tmp, y_tr, y_tmp = train_test_split(
        X, y, test_size=0.4, random_state=seed, stratify=y)
    X_val, X_te, y_val, y_te = train_test_split(
        X_tmp, y_tmp, test_size=0.5, random_state=seed, stratify=y_tmp)

    scaler = StandardScaler().fit(X_tr)
    X_tr = scaler.transform(X_tr)
    X_val = scaler.transform(X_val)
    X_te = scaler.transform(X_te)

    X_res, y_res = SMOTE(random_state=seed).fit_resample(X_tr, y_tr)

    # 代价敏感：对欺诈类样本加权（对应原 AdaCost 的 1.25 倍误判代价，做简化实现）
    sw = np.where(y_res == -1, 1.25, 1.0)
    models = {
        "KNN": KNeighborsClassifier(n_neighbors=3),
        "Logistic": LogisticRegression(max_iter=500),
        "BernoulliNB": BernoulliNB(),
        "DecisionTree": DecisionTreeClassifier(random_state=seed),
        "RandomForest": RandomForestClassifier(random_state=seed, n_jobs=1),
        "AdaBoost(cost-sensitive)": AdaBoostClassifier(
            estimator=DecisionTreeClassifier(max_depth=1, random_state=seed),
            n_estimators=300, learning_rate=0.5, random_state=seed),
    }
    rows = []
    for name, model in models.items():
        t0 = time.time()
        if name.startswith("AdaBoost"):
            model.fit(X_res, y_res, sample_weight=sw)
        else:
            model.fit(X_res, y_res)
        pred = model.predict(X_te)
        if hasattr(model, "predict_proba"):
            classes = list(model.classes_)
            proba = model.predict_proba(X_te)[:, classes.index(-1)]
        else:
            proba = None
        rows.append({
            "model": name,
            "accuracy": float(accuracy_score(y_te, pred)),
            "recall": float(recall_score(y_te, pred, pos_label=-1, zero_division=0)),
            "f1": float(f1_score(y_te, pred, pos_label=-1, zero_division=0)),
            "auc": float(roc_auc_score((y_te == -1).astype(int), proba)) if proba is not None else None,
            "confusion_matrix": confusion_matrix(y_te, pred, labels=[1, -1]).tolist(),
            "seconds": round(time.time() - t0, 2),
        })
    return {
        "n_total": int(len(X)),
        "n_train_before_smote": int(len(X_tr)),
        "n_train_after_smote": int(len(X_res)),
        "n_val": int(len(X_val)),
        "n_test": int(len(X_te)),
        "metrics": rows,
    }


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default=None, help="真实 claim.csv 路径")
    ap.add_argument("--demo", action="store_true", help="合成数据冒烟测试，不写入项目指标")
    args = ap.parse_args()
    if args.demo or not args.data:
        print("[DEMO] 未提供 --data，使用合成数据验证流程；该输出不是项目结果。")
        X, y = demo_data()
        result = run(X, y)
        print(json.dumps(result, ensure_ascii=False, indent=2))
        out = os.path.join(os.path.dirname(__file__), "demo_result.json")
        with open(out, "w", encoding="utf-8") as f:
            json.dump({**result, "note": "SYNTHETIC DEMO - NOT A PROJECT RESULT"}, f, ensure_ascii=False, indent=2)
        print("saved", out)
    else:
        X, y = load_data(args.data)
        result = run(X, y)
        print(json.dumps(result, ensure_ascii=False, indent=2))
        out = os.path.join(os.path.dirname(__file__), "result.json")
        with open(out, "w", encoding="utf-8") as f:
            json.dump(result, f, ensure_ascii=False, indent=2)
        print("saved", out)
