package config

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"strconv"
	"strings"
	"time"
)

// Config 判题机运行配置。来源优先级：环境变量 > Nacos > 默认值。
type Config struct {
	ServerName     string
	Port           int
	ServerIP       string
	MaxTaskNum     int
	JudgeToken     string
	SandboxURL     string
	NacosURL       string
	NacosUser      string
	NacosPass      string
	DBHost         string
	DBPort         int
	DBName         string
	DBUser         string
	DBPass         string
	TestcaseDir    string
	SPJDir         string
	InteractiveDir string
	RegisterDB     bool
}

func env(k, def string) string {
	if v := strings.TrimSpace(os.Getenv(k)); v != "" {
		return v
	}
	return def
}

func envBool(k string, def bool) bool {
	v := strings.TrimSpace(os.Getenv(k))
	if v == "" {
		return def
	}
	return !strings.EqualFold(v, "false") && v != "0"
}

func envInt(k string, def int) int {
	if v := os.Getenv(k); v != "" {
		if n, err := strconv.Atoi(v); err == nil {
			return n
		}
	}
	return def
}

// Load 读取环境变量，并尝试从 Nacos 补齐数据库/令牌等敏感配置。
func Load() (*Config, error) {
	c := &Config{
		ServerName:     env("JUDGE_SERVER_NAME", "hoj-judger-1"),
		ServerIP:       env("JUDGE_SERVER_IP", ""),
		Port:           envInt("JUDGE_SERVER_PORT", 8088),
		MaxTaskNum:     envInt("MAX_TASK_NUM", -1),
		JudgeToken:     env("JUDGE_TOKEN", ""),
		SandboxURL:     env("SANDBOX_URL", "http://localhost:5050"),
		NacosURL:       env("NACOS_URL", "127.0.0.1:8848"),
		NacosUser:      env("NACOS_USERNAME", "nacos"),
		NacosPass:      env("NACOS_PASSWORD", "nacos"),
		TestcaseDir:    env("TESTCASE_DIR", "/judge/test_case"),
		SPJDir:         env("SPJ_DIR", "/judge/spj"),
		InteractiveDir: env("INTERACTIVE_DIR", "/judge/interactive"),
		RegisterDB:     envBool("JUDGE_REGISTER_DB", true),
	}

	// 从 Nacos 读取 hoj-prod.yml 补齐
	if remote, err := fetchNacosConfig(c, "hoj-prod.yml"); err == nil && remote != "" {
		flat := flattenYAML(remote)
		c.DBHost = first(c.DBHost, flat["hoj.db.host"])
		c.DBName = first(c.DBName, flat["hoj.db.name"])
		c.DBUser = first(c.DBUser, flat["hoj.db.username"])
		c.DBPass = first(c.DBPass, flat["hoj.db.password"])
		if p := flat["hoj.db.port"]; p != "" && c.DBPort == 0 {
			c.DBPort = atoi(p, 3306)
		}
		c.JudgeToken = first(c.JudgeToken, flat["hoj.judge.token"])
	} else if err != nil {
		// Nacos 不可用时不阻断启动，允许纯环境变量运行
		fmt.Fprintf(os.Stderr, "[Warn] 读取 Nacos 配置失败: %v\n", err)
	}

	// 环境变量最后覆盖
	if v := os.Getenv("DB_HOST"); v != "" {
		c.DBHost = v
	}
	if v := os.Getenv("DB_NAME"); v != "" {
		c.DBName = v
	}
	if v := os.Getenv("DB_USERNAME"); v != "" {
		c.DBUser = v
	}
	if v := os.Getenv("DB_PASSWORD"); v != "" {
		c.DBPass = v
	}
	c.DBPort = envInt("DB_PORT", c.DBPort)
	if c.DBPort == 0 {
		c.DBPort = 3306
	}
	if c.DBName == "" {
		c.DBName = "hoj"
	}
	if c.DBUser == "" {
		c.DBUser = "root"
	}

	// max-task-num=-1 表示 核数+1（与 Java 版一致）
	if c.MaxTaskNum <= 0 {
		c.MaxTaskNum = numCPU() + 1
	}
	return c, nil
}

func first(vals ...string) string {
	for _, v := range vals {
		if strings.TrimSpace(v) != "" {
			return strings.TrimSpace(v)
		}
	}
	return ""
}

func atoi(s string, def int) int {
	if n, err := strconv.Atoi(strings.TrimSpace(s)); err == nil {
		return n
	}
	return def
}

func numCPU() int {
	n := envInt("GOMAXPROCS", 0)
	if n > 0 {
		return n
	}
	return runtimeNumCPU()
}

// fetchNacosConfig 先登录拿 token，再拉取配置。Nacos 未开鉴权时可直接拉取。
func fetchNacosConfig(c *Config, dataID string) (string, error) {
	base := c.NacosURL
	if !strings.HasPrefix(base, "http") {
		base = "http://" + base
	}
	cli := &http.Client{Timeout: 6 * time.Second}

	accessToken := ""
	if resp, err := cli.PostForm(base+"/nacos/v1/auth/users/login", url.Values{
		"username": {c.NacosUser},
		"password": {c.NacosPass},
	}); err == nil {
		defer resp.Body.Close()
		var out struct {
			AccessToken string `json:"accessToken"`
		}
		if json.NewDecoder(resp.Body).Decode(&out) == nil {
			accessToken = out.AccessToken
		}
	}

	q := url.Values{}
	q.Set("dataId", dataID)
	q.Set("group", "DEFAULT_GROUP")
	if accessToken != "" {
		q.Set("accessToken", accessToken)
	}
	resp, err := cli.Get(base + "/nacos/v1/cs/configs?" + q.Encode())
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	if err != nil {
		return "", err
	}
	if resp.StatusCode != 200 {
		return "", fmt.Errorf("nacos 返回 %d: %s", resp.StatusCode, string(body))
	}
	return string(body), nil
}

// nacosLogin 登录 Nacos 取 accessToken（未开鉴权时返回空串）。
func nacosLogin(c *Config) string {
	base := nacosBase(c)
	cli := &http.Client{Timeout: 6 * time.Second}
	resp, err := cli.PostForm(base+"/nacos/v1/auth/users/login", url.Values{
		"username": {c.NacosUser},
		"password": {c.NacosPass},
	})
	if err != nil {
		return ""
	}
	defer resp.Body.Close()
	var out struct {
		AccessToken string `json:"accessToken"`
	}
	if json.NewDecoder(resp.Body).Decode(&out) == nil {
		return out.AccessToken
	}
	return ""
}

func nacosBase(c *Config) string {
	if strings.HasPrefix(c.NacosURL, "http") {
		return c.NacosURL
	}
	return "http://" + c.NacosURL
}

// ServerAddress 返回注册/入库使用的 IP（环境变量优先，否则自动探测）。
func (c *Config) ServerAddress() string {
	if strings.TrimSpace(c.ServerIP) != "" {
		return strings.TrimSpace(c.ServerIP)
	}
	return detectLocalIP()
}

// RegisterToNacos 以 ephemeral 实例注册判题机并保持心跳，供 backend 的 ChooseUtils 发现。
func RegisterToNacos(c *Config) error {
	base := nacosBase(c)
	ip := c.ServerAddress()
	token := nacosLogin(c)

	// metadata 与 Java 注册保持一致：Dashboard 用 metadata.judgeName 显示名称
	metadata := fmt.Sprintf(`{"judgeName":%q,"maxTaskNum":%q,"maxRemoteTaskNum":"0"}`,
		c.ServerName, strconv.Itoa(c.MaxTaskNum))
	form := url.Values{
		"serviceName": {"hoj-judgeserver"},
		"ip":          {ip},
		"port":        {strconv.Itoa(c.Port)},
		"ephemeral":   {"true"},
		"weight":      {"1"},
		"metadata":    {metadata},
	}
	if token != "" {
		form.Set("accessToken", token)
	}
	req, err := http.NewRequest(http.MethodPost, base+"/nacos/v1/ns/instance", strings.NewReader(form.Encode()))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	// Nacos 2.x 支持以服务端身份头鉴权（与 healthcheck 一致），无需先登录
	req.Header.Set(env("NACOS_AUTH_IDENTITY_KEY", "serverIdentity"), env("NACOS_AUTH_IDENTITY_VALUE", "security"))
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		b, _ := io.ReadAll(resp.Body)
		return fmt.Errorf("注册失败 %d: %s", resp.StatusCode, string(b))
	}

	// 心跳，保证 ephemeral 实例不被剔除
	go func() {
		for {
			time.Sleep(5 * time.Second)
			beat := fmt.Sprintf(`{"serviceName":"hoj-judgeserver","ip":%q,"port":%d,"weight":1,"state":"UP","ephemeral":true}`, ip, c.Port)
			q := url.Values{"serviceName": {"hoj-judgeserver"}, "beat": {beat}}
			if token != "" {
				q.Set("accessToken", token)
			}
			beatReq, err := http.NewRequest(http.MethodPut, base+"/nacos/v1/ns/instance/beat?"+q.Encode(), nil)
			if err != nil {
				continue
			}
			beatReq.Header.Set(env("NACOS_AUTH_IDENTITY_KEY", "serverIdentity"), env("NACOS_AUTH_IDENTITY_VALUE", "security"))
			if r, err := http.DefaultClient.Do(beatReq); err == nil {
				_ = r.Body.Close()
			}
		}
	}()
	return nil
}
