package judge

// 与 Constants.Judge 对齐的状态码。
const (
	StatusAC int = 0
	StatusTLE    = 1
	StatusMLE    = 2
	StatusRE     = 3
	StatusSE     = 4
	StatusPending = 5
	StatusCompiling = 6
	StatusJudging = 7
	StatusPA      = 8
	StatusCancelled = -4
	StatusPE        = -3
	StatusCE        = -2
	StatusWA        = -1
)

// mapSandboxStatus 对齐 SandboxRun.RESULT_MAP_STATUS。
func mapSandboxStatus(s string) int {
	switch s {
	case "Accepted":
		return StatusAC
	case "Time Limit Exceeded":
		return StatusTLE
	case "Memory Limit Exceeded":
		return StatusMLE
	case "Output Limit Exceeded", "Nonzero Exit Status", "Signalled":
		return StatusRE
	default: // Internal Error / File Error / 其他
		return StatusSE
	}
}

var signals = []string{
	"", "Hangup", "Interrupt", "Quit", "Illegal instruction", "Trace/breakpoint trap",
	"Aborted", "Bus error", "Floating point exception", "Killed", "User defined signal 1",
	"Segmentation fault", "User defined signal 2", "Broken pipe", "Alarm clock", "Terminated",
}

func signalName(code int) string {
	if code >= 0 && code < len(signals) {
		return signals[code]
	}
	return "Unknown signal"
}
