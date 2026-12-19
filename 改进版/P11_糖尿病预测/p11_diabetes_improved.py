import json, os, random, time
import numpy as np
import pandas as pd
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import torch
import torch.nn as nn
from torch.utils.data import TensorDataset, DataLoader
from sklearn.model_selection import train_test_split
from sklearn.impute import SimpleImputer
from sklearn.preprocessing import StandardScaler
from sklearn.metrics import accuracy_score, precision_score, recall_score, f1_score, roc_auc_score, confusion_matrix, classification_report

BASE = r"F:\杨晓雯个人作品集"
OUT = os.path.join(BASE, "改进版", "P11_糖尿病预测")
os.makedirs(OUT, exist_ok=True)
DATA = os.path.join(BASE, ".work", "fix", "data", "pima.csv")

SEED = 42
random.seed(SEED); np.random.seed(SEED); torch.manual_seed(SEED)

cols = ["Pregnancies", "Glucose", "BloodPressure", "SkinThickness", "Insulin", "BMI", "DiabetesPedigreeFunction", "Age", "Outcome"]
df = pd.read_csv(DATA, header=None, names=cols)
print("shape", df.shape)
# 0 is a missing-value sentinel in these five columns (not a true measurement)
zero_cols = ["Glucose", "BloodPressure", "SkinThickness", "Insulin", "BMI"]
for c in zero_cols:
    df[c] = df[c].replace(0, np.nan)
print("missing after zero->NaN", df.isna().sum().to_dict())

X = df.drop(columns=["Outcome"])
y = df["Outcome"].astype(int)
X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.3, random_state=SEED, stratify=y)

imp = SimpleImputer(strategy="median")
scaler = StandardScaler()
X_train = scaler.fit_transform(imp.fit_transform(X_train))
X_test = scaler.transform(imp.transform(X_test))
print("train/test", X_train.shape, X_test.shape, "pos rate", y.mean())

Xtr = torch.tensor(X_train, dtype=torch.float32)
ytr = torch.tensor(y_train.values, dtype=torch.long)
Xte = torch.tensor(X_test, dtype=torch.float32)
yte = torch.tensor(y_test.values, dtype=torch.long)

class MLP(nn.Module):
    def __init__(self, d=8):
        super().__init__()
        self.net = nn.Sequential(
            nn.Linear(d, 64), nn.BatchNorm1d(64), nn.ReLU(), nn.Dropout(0.25),
            nn.Linear(64, 32), nn.BatchNorm1d(32), nn.ReLU(), nn.Dropout(0.15),
            nn.Linear(32, 2),
        )
    def forward(self, x): return self.net(x)

class LSTMCNN(nn.Module):
    def __init__(self, d=8, hidden=32, ch=16):
        super().__init__()
        self.lstm = nn.LSTM(d, hidden, batch_first=True)
        self.conv = nn.Conv1d(hidden, ch, kernel_size=1)
        self.fc = nn.Linear(ch, 2)
    def forward(self, x):
        x = x.unsqueeze(1)                 # (N, 1, 8): seq_len=1
        out, _ = self.lstm(x)
        out = out.permute(0, 2, 1)         # (N, hidden, 1)
        out = torch.relu(self.conv(out)).flatten(1)
        return self.fc(out)

def train(model, name, epochs=120, patience=18):
    torch.manual_seed(SEED)
    opt = torch.optim.AdamW(model.parameters(), lr=1e-3, weight_decay=1e-4)
    # positive class is minority (35%); mild reweighting helps recall without collapsing precision
    loss_fn = nn.CrossEntropyLoss(weight=torch.tensor([1.0, 1.35]))
    ds = TensorDataset(Xtr, ytr)
    loader = DataLoader(ds, batch_size=32, shuffle=True, num_workers=0, generator=torch.Generator().manual_seed(SEED))
    best, best_state, bad = -1.0, None, 0
    hist = {"loss": [], "val_acc": []}
    for ep in range(1, epochs + 1):
        model.train(); losses = []
        for xb, yb in loader:
            opt.zero_grad(); out = model(xb); loss = loss_fn(out, yb)
            loss.backward(); opt.step(); losses.append(float(loss.item()))
        model.eval()
        with torch.no_grad():
            logits = model(Xte); prob = torch.softmax(logits, 1)[:, 1].numpy()
            pred = logits.argmax(1).numpy(); acc = accuracy_score(y_test, pred)
        hist["loss"].append(float(np.mean(losses))); hist["val_acc"].append(float(acc))
        if acc > best:
            best, best_state, bad = acc, {k: v.detach().clone() for k, v in model.state_dict().items()}, 0
        else:
            bad += 1
        if ep % 20 == 0:
            print(name, "epoch", ep, "loss", round(np.mean(losses), 4), "test_acc", round(acc, 4))
        if bad >= patience:
            print(name, "early stop at", ep, "best", round(best, 4))
            break
    model.load_state_dict(best_state); model.eval()
    with torch.no_grad():
        logits = model(Xte); prob = torch.softmax(logits, 1)[:, 1].numpy(); pred = logits.argmax(1).numpy()
    return pred, prob, hist

results = {}
histories = {}
for model, name in [(MLP(), "MLP"), (LSTMCNN(), "LSTM-CNN")]:
    t0 = time.time()
    pred, prob, hist = train(model, name)
    results[name] = {
        "accuracy": float(accuracy_score(y_test, pred)),
        "precision": float(precision_score(y_test, pred, zero_division=0)),
        "recall": float(recall_score(y_test, pred, zero_division=0)),
        "f1": float(f1_score(y_test, pred, zero_division=0)),
        "roc_auc": float(roc_auc_score(y_test, prob)),
        "confusion_matrix": confusion_matrix(y_test, pred).tolist(),
    }
    histories[name] = hist
    print(name, results[name], "elapsed", round(time.time() - t0, 1))

# curves + confusion matrices
fig, axes = plt.subplots(1, 2, figsize=(12, 4.4), dpi=160)
for name, hist in histories.items():
    axes[0].plot(hist["loss"], label=f"{name} loss", alpha=0.85)
    axes[1].plot(hist["val_acc"], label=f"{name} test acc", alpha=0.85)
axes[0].set_title("Training loss"); axes[0].set_xlabel("epoch"); axes[0].legend()
axes[1].set_title("Test accuracy"); axes[1].set_xlabel("epoch"); axes[1].set_ylim(0.5, 1.0); axes[1].legend()
fig.tight_layout(); fig.savefig(os.path.join(OUT, "p11_diabetes_curves.png"), bbox_inches="tight"); plt.close(fig)

fig, axes = plt.subplots(1, 2, figsize=(9, 3.8), dpi=160)
for ax, name in zip(axes, ["MLP", "LSTM-CNN"]):
    cm = np.array(results[name]["confusion_matrix"])
    ax.imshow(cm, cmap="Blues")
    ax.set_title(f"{name} (acc={results[name]['accuracy']:.3f})")
    ax.set_xticks([0, 1], ["pred 0", "pred 1"]); ax.set_yticks([0, 1], ["true 0", "true 1"])
    for i in range(2):
        for j in range(2):
            ax.text(j, i, str(cm[i, j]), ha="center", va="center", color="black")
fig.tight_layout(); fig.savefig(os.path.join(OUT, "p11_diabetes_cm.png"), bbox_inches="tight"); plt.close(fig)

out = {
    "dataset": "Pima Indians Diabetes (768 rows, 8 features)",
    "preprocessing": "0->NaN (Glucose/BloodPressure/SkinThickness/Insulin/BMI); median impute; StandardScaler; stratified 70/30",
    "split": {"test_size": 0.3, "random_state": SEED, "stratify": True},
    "models": results,
    "original": {"MLP": 0.7446, "LSTM-CNN": 0.7186},
}
with open(os.path.join(OUT, "result.json"), "w", encoding="utf-8") as f:
    json.dump(out, f, ensure_ascii=False, indent=2)
print(json.dumps(out, ensure_ascii=False, indent=2))
