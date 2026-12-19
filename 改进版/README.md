# 作品集弱项复跑记录

> 本目录只记录“能拿到原始数据、能复现、能解释”的改进。
> 没有原始数据的项目不伪造指标；对应说明见文末“数据缺口”。

## 1. 已复跑（3 项）

### P08 钻石价格预测：修正编码与评估口径

- 数据：`diamonds.csv`（ggplot2 `data-raw` 公开数据，53,940 行；清洗后 53,907 行）
- 改动：
  - 用 `OneHotEncoder` 替代 `LabelEncoder` 处理 `cut/color/clarity`；数值列标准化。
  - 随机森林与 XGBoost 都在同一 `test_size=0.3, random_state=7` 测试集上评估。
  - 保留 5 折 CV，模型与原始实验一致。
- 结果：
  - 线性模型 CV RMSE 从 1,345.57 降到 1,127.19（OneHot 修正了无序类别的虚假顺序）。
  - RF：CV 556.12，测试 RMSE 556.53，MAE 275.05，R² 0.9804。
  - XGB：CV 565.59，测试 RMSE 562.72，MAE 287.35，R² 0.9800。
- 结论：**不能再说“XGB 全面最优”**；RF 在 CV 和测试集都略优于 XGB。树模型指标没有比原实验更高（原 RF 553.13 / XGB 554.03），但口径更可信。
- 文件：`改进版/P08_钻石价格预测/`

### P11 糖尿病 LSTM-CNN：小样本表格数据的正确打开方式

- 数据：Pima Indians Diabetes（768 行、8 特征；`jbrownlee/Datasets` 公开数据）
- 改动：
  - `Glucose/BloodPressure/SkinThickness/Insulin/BMI` 中的 0 还原为缺失值（分别 5/35/227/374/11 个），中位数插补。
  - 分层 70/30 划分；标准化只在训练集拟合。
  - 类别加权（正类 1.35）+ 早停（patience 18），MLP 与 LSTM-CNN 使用同一训练/测试划分。
- 结果（同一测试集 231 条）：
  - MLP：75.32%（原 74.46%），正类召回 0.605，AUC 0.817。
  - LSTM-CNN：76.19%（原 71.86%，+4.33pp），正类召回 0.667，AUC 0.828。
- 结论：修复缺失值后 LSTM-CNN 反超 MLP；但 Pima 只有 768 条，准确率上限不高，**不宜把 76% 包装成“高精度医疗模型”**。
- 文件：`改进版/P11_糖尿病预测/`

### P11 新闻文本聚类：字符 n-gram + SVD + KMeans

- 数据：`F:\自然语言处理作业\数据\news.csv`（1,900 条、4 类）
- 改动：
  - 词级 TF-IDF（依赖 jieba）改为 `char_wb` 2–4 gram、30,000 特征、`sublinear_tf`。
  - `TruncatedSVD(50)` + L2 归一化 + `KMeans(k=6, n_init=10)`；保持原实验 k=6，便于对比。
- 结果：
  - 轮廓系数 0.0563 → **0.1381**。
  - ARI 0.4263 → **0.7022**。
  - NMI 0.7318。
- 结论：ARI 明显提升，但轮廓仍偏低（短文本稀疏、簇边界重叠）；k=6 时 4 个真实类别被拆成 6 簇，ARI 不能当分类准确率。
- 文件：`改进版/P11_新闻文本聚类/`

## 2. 代码已修复、但原始数据缺失（不产生新指标）

### P07 医保稽核

- 原问题：SMOTE 在 train/test 划分之前执行，合成样本可能泄漏；汇总表与单次打印的 AdaCostBoost ACC 不一致（0.9617 vs 0.9713）。
- 修复：`improved_claim.py` 改为先分层 60/20/20 划分，再只在训练集 SMOTE；测试集保持原始分布；代价敏感 AdaBoost 用样本权重近似 AdaCost；统一输出 ACC/Recall/F1/AUC。
- 运行方式：
  ```powershell
  E:\Anaconda\python.exe .\改进版\P07_医保稽核\improved_claim.py --data <claim.csv>
  ```
- 当前状态：原始 `claim.csv` 不在本机，**尚未产生可替换原表的新指标**；`--demo` 仅用于冒烟测试，输出明确标注 `SYNTHETIC DEMO`，不得当作项目结果。

### P11 其他实验（GPT-2 / ViT / CIFAR-10 / 花朵 / 中药 / 电力 / 垃圾 / 空气）

| 实验 | 缺失数据 | 状态 |
|---|---|---|
| GPT-2 新闻 15 类 | `E:\大四上  深度学习\news.csv`（15 类、4,481 条，`brief` 列） | 本地只有 4 类 1,900 条 `news.csv`，任务不同，未替换原 55.63%；大屏已移除该失败项 |
| ViT 64 类 | `mini-imagenet-sxc` | 1.24% 为 2 epoch 欠训练，原数据缺失，不建议展示 |
| CIFAR-10 | `cifar-10-batches-py` | 下载 170 MB 速度约 0.4 MB/min，本机未保留，未重跑 |
| 花朵 | `flower_data` | 原数据未保留 |
| 中药 | 中药图片数据集 | 原数据未保留 |
| 电力 | 电力负荷数据 | 原数据未保留 |
| 垃圾 | 垃圾分类数据 | 原数据未保留 |
| 空气 | 空气质量数据 | 原数据未保留 |

> 若后续拿到上述数据，按对应 Notebook 的 `DATA_PATH` 放入即可复跑；`改进版` 目录可以继续补充脚本与结果。

## 3. 复现脚本

| 项目 | 脚本 | 说明 |
|---|---|---|
| P08 钻石价格预测 | `P08_钻石价格预测/p08_improved.py` | 生成 `p08_result.png` 与 `result.json` |
| P11 糖尿病预测 | `P11_糖尿病预测/p11_diabetes_improved.py` | 生成 `p11_diabetes_curves.png`、`p11_diabetes_cm.png` 与 `result.json` |
| P11 新闻文本聚类 | `P11_新闻文本聚类/p11_news_cluster_improved.py` | 生成 `p11_news_tsne.png`、`cluster_label_crosstab.csv` 与 `result.json` |
| P07 医保稽核 | `P07_医保稽核/improved_claim.py` | 需要 `--data <claim.csv>`，无真实数据时不产生新指标 |

> 脚本中的 `BASE` / `DATA` 是作者本机路径，复现前请改为自己的数据位置。P08 使用公开的 `diamonds.csv`，P11 糖尿病使用 Pima Indians Diabetes 数据集，P11 新闻聚类需要 1,900 条 4 类 `news.csv`（未随仓库提供）。

## 在线查看

- 可视化大屏：<https://wendy050899.github.io/>
- 可视化图表画廊：<https://wendy050899.github.io/gallery.html>
- GitHub 仓库：<https://github.com/Wendy050899/Wendy050899.github.io>

### 扫码访问

| 在线大屏 | 可视化图表画廊 |
|:---:|:---:|
| <img src="assets/qrcode.png" width="200" alt="在线大屏二维码"> | <img src="assets/qrcode_gallery.png" width="200" alt="图表画廊二维码"> |
| <https://wendy050899.github.io/> | <https://wendy050899.github.io/gallery.html> |

> 返回 [作品集首页](../README.md)
