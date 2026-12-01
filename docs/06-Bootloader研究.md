# 06 · 顺带做的 Bootloader 研究（结论：解不了，但把链条摸清了）

> 这是本项目「副产品」。本来是为了回答一个问题：**这台 X300 的 BL 有没有可能解？**
> 答案是没有。但过程中的东西对做 vivo/MTK 逆向的人应该有用，所以一并放出。

---

## 一、先把结论摆出来

| 项目 | 结论 |
|---|---|
| 官方解锁通道 | **不存在**。vivo（含 iQOO）国行不提供 BL 解锁，网上「深度测试/开发者平台申请」全是引流文 |
| `oem_unlock_allowed` | **0**（设备自己说的） |
| `fastboot flashing unlock` | 即使执行也只会被拒或重启，不会成功，也不会擦数据（因为解锁资格校验先失败） |
| 安全启动 | **开启**：`[SBC] sbc_en = 1`、`img_auth_required = 1`、`lock_state = 0x4 (LKS_LOCK)` |
| 硬改镜像 | 不可能：所有镜像签名由 **OTP 里的私钥**签发，固件里只有公钥 |
| 唯一理论出路 | 找 preloader / BROM 层漏洞，绕过镜像验签。MT6993 上目前没有公开的 |

---

## 二、证据链（全是真机数据）

### 1. 运行时属性

```
ro.boot.secureboot_enable   = 1
ro.boot.flash.locked        = 1
ro.boot.flashlocked         = 1
ro.boot.vbmeta.device_state = locked
ro.boot.verifiedbootstate   = green
ro.boot.veritymode          = enforcing
ro.boot.oemfuse             = 0x0
ro.oem_unlock_supported     = (空)
persist.sys.oem_switched_yet= 1
androidboot.Vtrust.device   = no
androidboot.Vtrust.auth     = no
```

`oem_unlock_allowed = 0` 是 `getprop` 直读的，不是推断。

### 2. expdb 里的启动日志（最硬的证据）

`expdb.img` 里存着每次开机的完整串口日志，挖出来是这些：

```
[SEC] S-CHIP
[SEC] img_auth_required = 1
[SEC] g_sec_level = 0
[SBC] sbc_en = 1
[SEC] cert verify, part = lk_b, img = bl2_ext
[ver] ver:(verk,verc,otp)=(2, 2, 2) ok
[PART] part: lk_b img: bl2_ext cert vfy(20 ms)
[PART] load "lk_b" from 0x8aecf400 (dev) to 0xb8000000 (mem) [SUCCESS]
[PART] load speed: 474791KB/s, 1458560 bytes, 3ms
[SEC] img auth ok
[SEC_POLICY] sboot_state = 0x1
[SEC_POLICY] lock_state = 0x4
[SECH] Send mbx sha success
[SECH] hwrot_mailbox_rsa success
checkVtrust: oem fuse_check data:0, ret:0, test_ret:0
checkVtrust: oem fuse bit not set, not vtrust device
```

三个要点：

1. **验签逐镜像做**（`bl2_ext`、`lk_main_`… 每个都有 `cert vfy` 和 `img auth ok`）
2. **SHA 由软件算，RSA 由 SECH 硬件 mailbox 校验** —— 这意味着「哈希覆盖哪一段」是**软件决定的**，理论上存在操作空间（这也是某些公开教程「重定向哈希范围」的原理）
3. `oem fuse bit not set` + `not vtrust device` —— 设备不是「Vtrust 高安全态」，但这不等于能解锁，只是少了一道拦截

### 3. lk 分区的真实结构

`lk_b.img`（16,777,216 字节）不是一个整体，是**五段子镜像各带证书**：

| 偏移 | 内容 |
|---|---|
| `0x000000` | 一级头：magic `58881688`、size `0x1CE118`、name `lk` |
| `0x1CE320` | cert1（`0x6C5`）→ `0x1CEBF0` cert2（`0x40A`）→ `0x1CF200` **bl2_ext**（`0x164180` = 1,458,560 字节，与日志完全吻合） |
| `0x333580` | cert1 → cert2 → `0x334460` **aee**（`0x1679B8`） |
| `0x49C020` | cert1 → cert2 → `0x49CF00` **lk_main_**（`0xA5E50`） |
| `0x542F50` | cert1 → cert2 → `0x543E30` **lk_dtbo**（`0x13426A`） |
| `0x6782A0` | cert1 → cert2 → 末尾非零 `0x678F29` |

镜像块通用头（16 字节）：`magic(4) | size(4) | name(8)`；数据段固定在块首 **+0x200**。

### 4. 证书：能读，但签不了

- cert1 与 cert2 用**同一把 RSA-2048 公钥**（`n` = `c011c7af04e23ef1…d2b2f75f`，`e=65537`），subject/issuer 都是 `O=Mediatek, ST=Some-State, C=AU`
- 但用这把公钥去解 cert1/cert2 自己的签名，**解不出合法的 PKCS#1 v1.5 结构**（正序反序都试过）→ 说明签名者是另一把私钥，也就是 OTP 里的 MTK 根私钥
- cert2 内部还挂着 MediaTek 私有 OID（`1.3.6.1.4.1.11069.*`），其中 `1.3.6.1.4.1.11069.2.4.3` 的值就是**相邻子镜像头部的 SHA-256**（实测：bl2_ext 的 512 字节头 sha256 = `ace3153a8c7b4ac1f9b6048f42198ac68203759e61b90d281f8d66b6de3f3d0b`，出现在下一组 cert2 的扩展里）

**结论**：改 lk 的任何一个字节 → 子镜像哈希变 → 验签失败 → 拒绝启动。除非能让「验签代码去算别的范围」。

---

## 三、secure 分区里的解锁 token（有意思的部分）

`secure.img`（10,485,760 字节，几乎全空）在偏移 `0x1000` 有一段 **624 字节**的记录：

```
emmcid=01ce003900370064003900650063003300350035003800340063
&extra=1791115393483
&key=yolk
&op=EA0
&seed=xjk9
&ver=AS<512 个十六进制字符>
```

拆开看：

- 前 **112 字节**是「消息」
- `&ver=AS` 之后 512 个 hex 字符 = **256 字节 RSA-2048 签名**
- `sha256(前 112 字节)` = `4e28db61f3ebecafc365f9c8434f0347219b39d902e250a037b4e9003b33adbb`
- 用前面那把公钥验签 → **PKCS#1 v1.5 通过，摘要完全一致**

也就是说：**这是 vivo 服务器签发的、真签了的授权记录**，`emmcid` 就是这颗 emmc 的唯一 ID。

### token 的完整格式（从 lk 反编译出来）

```
FUN_40088108(cmd, buf, len):
    message = buf[0 : len-0x200]          ← 前 len-512 字节
    sig     = hexdecode(buf[len-0x200:])  ← 尾部 512 字符 = 256 字节签名
    digest  = sha256(message)
    avb_rsa_verify(pubkey, keylen, sig, 0x100, digest, 32)
```

外加**防重放**：`FUN_400878f4()` 用硬件 TRNG 生成 128 字节随机串，明文塞进消息里，验签时要求「消息里必须含本次开机的挑战串」。所以**抓下来的旧 token 不能重放**。

`lk` 里还有 7 条命令表（`0x401C5840`，每条 `0x68` 字节）：

```
chocolate / unlock / unlock2 / engineermode / vivoroot / (2 条无名)
```

其中 `vivoroot` 那条走 `FUN_40088630`：**读 secure 失败会回退读 persist**，然后验签、取分区内容最后 4 字节作为调试位。

---

## 四、为什么最后停手

公开教程里有一条路：给 `lk` 打二进制补丁，强制它走解锁分支（不改 RPMB/seccfg 里的真实锁状态），再用 cert2「哈希范围重定向」过签名，最后用 MTK 工具刷入。

我们停在这一步的原因很直接：

1. 重定向是否可行，取决于 **preloader 里算哈希范围那段代码**的具体写法；
2. 这个 preloader 用 Ghidra 反编译质量极差（巨型函数 + 初始化表混淆），拿不到可信的函数边界；
3. 这台机器 **BROM 已加固**（`vivo_brom_flag=1`）、**无 EDL 可救**、**无备份** —— 一次验签失败就是真砖。

投入产出比不成立：读到「大概率砖、小概率成」，就不该拿唯一的手机去赌。所以转向了不改分区的临时 root，也就是本项目。

---

## 五、留给别人的线索（如果你要继续）

1. `bl2_ext`（1,458,560 字节）就是 lk 的 stage-2，比 preloader 干净得多，建议从它下手找「哈希范围构造」；
2. `secure.img` 那条记录的 `op=EA0`、`seed=xjk9`、`key=yolk` 三个字段的语义还没解出来，解开就能知道这条 token 到底授权了什么操作；
3. `lk` 里的 `chocolate` 命令至今不知道干什么，可以试着从 fastboot 里发一个看反应（**只发命令，别带参数**）；
4. `persist` 分区里有 `sys.oem_unlock_allowed` 相关字段，但**改它没用**——运行时属性是 bootloader 传上来的，不是 persist 决定的。