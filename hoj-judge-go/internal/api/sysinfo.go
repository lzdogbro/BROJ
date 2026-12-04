package api

import (
	"bufio"
	"fmt"
	"net/http"
	"os"
	"runtime"
	"strconv"
	"strings"
	"sync"
)

// /get-sys-config 对齐 Java SystemConfigServiceImpl：后台 Dashboard 靠它展示判题机负载。
// 注意：Java 该接口直接返回 HashMap（不是 CommonResult）。

type cpuStat struct {
	idle  uint64
	total uint64
}

var (
	cpuMu   sync.Mutex
	prevCPU cpuStat
)

func readCPUStat() cpuStat {
	f, err := os.Open("/proc/stat")
	if err != nil {
		return cpuStat{}
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	if !sc.Scan() {
		return cpuStat{}
	}
	fields := strings.Fields(sc.Text())
	if len(fields) < 5 || fields[0] != "cpu" {
		return cpuStat{}
	}
	var total, idle uint64
	for i, v := range fields[1:] {
		n, err := strconv.ParseUint(v, 10, 64)
		if err != nil {
			continue
		}
		total += n
		if i == 3 || i == 4 { // idle, iowait
			idle += n
		}
	}
	return cpuStat{idle: idle, total: total}
}

func cpuPercent() float64 {
	cpuMu.Lock()
	defer cpuMu.Unlock()
	cur := readCPUStat()
	if prevCPU.total == 0 || cur.total <= prevCPU.total {
		prevCPU = cur
		return 0
	}
	dTotal := cur.total - prevCPU.total
	dIdle := cur.idle - prevCPU.idle
	prevCPU = cur
	if dTotal == 0 {
		return 0
	}
	return float64(dTotal-dIdle) * 100 / float64(dTotal)
}

func memPercent() float64 {
	f, err := os.Open("/proc/meminfo")
	if err != nil {
		return 0
	}
	defer f.Close()
	var total, avail uint64
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		fields := strings.Fields(sc.Text())
		if len(fields) < 2 {
			continue
		}
		n, err := strconv.ParseUint(fields[1], 10, 64)
		if err != nil {
			continue
		}
		switch fields[0] {
		case "MemTotal:":
			total = n
		case "MemAvailable:":
			avail = n
		}
	}
	if total == 0 {
		return 0
	}
	return float64(total-avail) * 100 / float64(total)
}

func (h *handler) sysConfig(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, map[string]any{
		"cpuCores":          runtime.NumCPU(),
		"percentCpuLoad":    fmt.Sprintf("%.2f%%", cpuPercent()),
		"percentMemoryLoad": fmt.Sprintf("%.2f%%", memPercent()),
	})
}
