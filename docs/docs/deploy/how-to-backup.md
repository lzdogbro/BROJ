# 如何备份

### 使用 deploy.sh 恢复服务器数据库备份

将服务器发送的数据库备份放到仓库根目录 `backup/`，支持：

- `hoj_YYYY-MM-DD_HH-MM-SS_mysql_*.sql.zip` 或 `hoj_YYYY-MM-DD_HH-MM-SS_mysql_*.zip`
- 旧版未压缩的 `hoj_*.sql`

ZIP 内必须只有一个非空 SQL 文件，可以带目录。例如现有备份结构：

```text
hoj_2026-09-21_15-10-28_mysql_data_e4bki.sql.zip
└── www/backup/database/hoj/
    └── hoj_2026-09-21_15-10-28_mysql_data_e4bki.sql
```

恢复需要主机安装 **Python 3**，使用标准库读取 ZIP，无需手动解压。脚本在 ZIP 和 SQL 中按**文件名中的备份日期、时间**选择最新一份，不使用上传后可能变化的文件修改时间。同一份备份的 ZIP 和解压 SQL 同时存在时优先 ZIP。

已有部署目录和构建产物时，在仓库根目录运行：

```bash
./deploy.sh up
```

此命令会重启本地部署服务。数据卷恢复按需要选择，数据库恢复提示会显示选中的文件名，确认后才清空 MySQL 数据目录并恢复。也可通过 `./deploy.sh` 的交互向导或 `./deploy.sh deploy` 使用同一恢复流程。无终端且未设置 `WIZ_RESTORE_BACKUP=yes` 时默认跳过数据库恢复。

脚本会先校验 ZIP 并完整生成 SQL 种子，再清空数据目录；损坏、空备份或包含多个 SQL 的 ZIP 会终止恢复，不会自动退回旧备份。随后按原流程重建 Nacos schema、回灌 `hoj-test.yml` / `hoj-prod.yml` 并应用增量表结构迁移。原始 ZIP 保留在 `backup/`。

:::warning
数据库恢复会替换目标部署的现有 MySQL 数据，请确认提示中的备份文件和 `MYHOJ_DEPLOY_DIR` 指向的部署目录。数据库 ZIP 不包含题目测试文件、上传文件等数据卷内容；如需恢复这些文件，另备匹配时点的数据卷备份。
:::

### 1. 单体部署

请到`~/hoj-deploy/standAlone`的目录下，即是与`docker-compose.yml`的文件同个目录下，该目录下有个叫`hoj`的文件夹，里面的文件夹介绍如下：

```html
hoj
├── file   		# 存储了上传的图片、上传的临时题目数据、markdown引用的文件等文件
├── judge  		# 存储了每个提交题目的评测过程产生的数据
├── log    		# 存储了hoj-backend项目的运行日志
├── testcase    # 存储了题目的评测数据
└── data        
    ├── mysql
    │   ├── data # 存储了MySQL数据库的数据
    ├── redis
    │   ├── data # 存储了redis产生的快照数据
```

那么，如果需要备份，只需将该`hoj`文件夹复制一份即可，在新的机器上重新部署新的hoj的时候，将该文件夹放置与`docker-compose.yml`一个目录下，使用`docker-compose up -d`即可启动恢复原来的数据。

:::tip

注意：在新机器上启用备份的数据的操作顺序如下：

1. 先将`hoj`文件夹先复制到`~/hoj-deploy/standAlone`目录里面（保证该目录无`hoj`文件夹，干净！）
2. 然后修改`.env`文件的配置，主要是`Redis`,`Nacos`,`MySQL`等的密码配置，与原先备份`hoj`文件夹时的老机器的配置一致！
3. 最后再使用`docker-compose up -d`启动！

:::



### 2. 分布式部署

- 主服务器（运行hoj-backend的服务器）

  请到`~/hoj-deploy/distributed/main`的目录下，即是与`docker-compose.yml`的文件同个目录下，该目录下有个叫`hoj`的文件夹，里面的文件夹介绍如下：

  ```html
  hoj
  ├── file   		# 存储了上传的图片、上传的临时题目数据、markdown引用的文件等文件
  ├── log    		# 存储了hoj-backend项目的运行日志
  ├── testcase    # 存储了题目的评测数据
  └── data        
      ├── mysql
      │   ├── data # 存储了MySQL数据库的数据
      ├── redis
      │   ├── data # 存储了redis产生的快照数据
  ```

- 判题服务器（运行hoj-judgeserver的服务器）

  请到`~/hoj-deploy/distributed/judgeserver`的目录下，即是与`docker-compose.yml`的文件同个目录下，该目录下有个叫`judge`的文件夹，里面的文件夹介绍如下：

  ```html
  judge
  ├── run  		# 存储了每个提交题目的评测过程产生的数据
  ├── log    		# 存储了hoj-judgeserver项目的运行日志
  ├── test_case   # 存储了题目的评测数据(每100s从主服务器同步)
  ├── spj         # 存储了SPJ的代码
  ```

那么，主要要备份的还是**主服务器**的数据，只需将该`hoj`文件夹复制一份即可，在新的机器上重新部署新的hoj的时候，将该文件夹放置与`docker-compose.yml`一个目录下，使用`docker-compose up -d`即可启动恢复原来的数据。

:::tip

注意：在新机器上启用备份的数据的操作顺序如下：

1. 先将`hoj`文件夹先复制到`~/hoj-deploy/distributed/main`目录里面（保证该目录无`hoj`文件夹，干净！）
2. 然后修改`.env`文件的配置，主要是`Redis`,`Nacos`,`MySQL`等的密码配置，与原先备份`hoj`文件夹时的老机器的配置一致！
3. 最后再使用`docker-compose up -d`启动！

:::
