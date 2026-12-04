export const JUDGE_STATUS = {
  '-10': {
    name: 'Not Submitted',
    short: 'NS',
    color: 'gray',
    type: 'info',
    rgb:'#909399'
  },
  '-5': {
    name: 'Submitted Unknown Result',
    short: 'SNR',
    color: 'gray',
    type: 'info',
    rgb:'#909399'
  },
  '-4': {
    name: 'Cancelled',
    short: 'CA',
    color: 'purple',
    type: 'info',
    rgb:'#676fc1'
  },
  '-3': {
    name: 'Presentation Error',
    short: 'PE',
    color: 'yellow',
    type: 'warning',
    rgb:'#f90'
  },
  '-2': {
    name: 'Compile Error',
    short: 'CE',
    color: 'yellow',
    type: 'warning',
    rgb:'#f90'
  },
  '-1': {
    name: 'Wrong Answer',
    short: 'WA',
    color: 'red',
    type: 'error',
    rgb:'#ed3f14'
  },
  '0': {
    name: 'Accepted',
    short: 'AC',
    color: 'green',
    type: 'success',
    rgb:'#19be6b'
  },
  '1': {
    name: 'Time Limit Exceeded',
    short: 'TLE',
    color: 'red',
    type: 'error',
    rgb:'#ed3f14'
  },
  '2': {
    name: 'Memory Limit Exceeded',
    short: 'MLE',
    color: 'red',
    type: 'error',
    rgb:'#ed3f14'
  },
  '3': {
    name: 'Runtime Error',
    short: 'RE',
    color: 'red',
    type: 'error',
    rgb:'#ed3f14'
  },
  '4': {
    name: 'System Error',
    short: 'SE',
    color: 'gray',
    type: 'info',
    rgb:'#909399'
  },
  '5': {
    name: 'Pending',
    color: 'yellow',
    type: 'warning',
    rgb:'#f90'
  },
  '6':{
    name: 'Compiling',
    short: 'CP',
    color: 'green',
    type: 'info',
    rgb:'#25bb9b'
  },
  '7': {
    name: 'Judging',
    color: 'blue',
    type: '',
    rgb:'#2d8cf0'
  },
  '8': {
    name: 'Partial Accepted',
    short: 'PAC',
    color: 'blue',
    type: '',
    rgb:'#2d8cf0'
  },
  '9': {
    name: 'Submitting',
    color: 'yellow',
    type: 'warning',
    rgb:'#f90'
  },
  '10':{
    name:"Submitted Failed",
    color:'gray',
    short:'SF',
    type: 'info',
    rgb:'#909399',
  }
}

export const JUDGE_STATUS_RESERVE={
  'ns':-10,
  'snr':-5,
  'ca':-4,
  'pe':-3,
  'ce':-2,
  'wa':-1,
  'ac':0,
  'tle':1,
  'mle':2,
  're':3,
  'se':4,
  'Pending':5,
  'Compiling':6,
  'Judging':7,
  'pa':8,
  'Submitting':9,
  'sf':10,
}

// 难度：洛谷 8 档，与「难度」标签一一对应（0=入门 … 7=NOI/NOI+/CTS）
// 颜色同步 tag 表里的标签颜色，改颜色时两处一起改
export const PROBLEM_LEVEL={
  '0':{
    name:{
      'zh-CN':'入门',
      'en-US':'Beginner',
      'zh-TW':'入門',
      'ja-JP':'入門',
      'ko-KR':'입문'
    },
    color:'#FE4C61'
  },
  '1':{
    name:{
      'zh-CN':'普及-',
      'en-US':'Novice',
      'zh-TW':'普及-',
      'ja-JP':'普及-',
      'ko-KR':'보급-'
    },
    color:'#F39C11'
  },
  '2':{
    name:{
      'zh-CN':'普及',
      'en-US':'Intermediate',
      'zh-TW':'普及',
      'ja-JP':'普及',
      'ko-KR':'보급'
    },
    color:'#FFC116'
  },
  '3':{
    name:{
      'zh-CN':'普及+/提高-',
      'en-US':'Intermediate+',
      'zh-TW':'普及+/提高-',
      'ja-JP':'普及+/上級-',
      'ko-KR':'보급+/향상-'
    },
    color:'#52C41A'
  },
  '4':{
    name:{
      'zh-CN':'提高',
      'en-US':'Advanced',
      'zh-TW':'提高',
      'ja-JP':'上級',
      'ko-KR':'향상'
    },
    color:'#13C2C2'
  },
  '5':{
    name:{
      'zh-CN':'提高+/省选-',
      'en-US':'Advanced+',
      'zh-TW':'提高+/省選-',
      'ja-JP':'上級+/省選-',
      'ko-KR':'향상+/선발-'
    },
    color:'#3498DB'
  },
  '6':{
    name:{
      'zh-CN':'省选/NOI-',
      'en-US':'Expert',
      'zh-TW':'省選/NOI-',
      'ja-JP':'省選/NOI-',
      'ko-KR':'선발/NOI-'
    },
    color:'#9D3DCF'
  },
  '7':{
    name:{
      'zh-CN':'NOI/NOI+/CTS',
      'en-US':'Master',
      'zh-TW':'NOI/NOI+/CTS',
      'ja-JP':'NOI/NOI+/CTS',
      'ko-KR':'NOI/NOI+/CTS'
    },
    color:'#0E1D69'
  }
}


export const REMOTE_OJ = [
  {
    name:'HDU',
    key:"HDU"
  },
  {
    name:"Codeforces",
    key:"CF"
  },
  {
    name:"POJ",
    key:"POJ"
  },
  {
    name:"GYM",
    key:"GYM"
  },
  {
    name:"AtCoder",
    key:"AC"
  },
  {
    name:"SPOJ",
    key:"SPOJ"
  },{
    name:"LIBREOJ",
    key: "LIBRE"
  }
]

export const CONTEST_STATUS = {
  'SCHEDULED': -1,
  'RUNNING': 0,
  'ENDED': 1
}

export const CONTEST_STATUS_REVERSE = {
  '-1': {
    name: 'Scheduled',
    color: '#f90'
  },
  '0': {
    name: 'Running',
    color: '#19be6b'
  },
  '1': {
    name: 'Ended',
    color: '#ed3f14'
  }
}

export const TRAINING_TYPE = {
  'Public':{
    color:'success',
    name:'Public'
  },
  'Private':{
    color:'danger',
    name:'Private'
  }
}

export const ASSIGNMENT_STATUS = {
  DRAFT: 0,
  PUBLISHED: 1
}

export const GROUP_TYPE = {
  PUBLIC: 1,
  PROTECTED: 2,
  PRIVATE: 3
}

export const GROUP_TYPE_REVERSE = {
  '1':{
    name: 'Public',
    color: 'success',
    tips: 'Group_Public_Tips',
  },
  '2':{
    name: 'Protected',
    color: 'warning',
    tips: 'Group_Protected_Tips',
  },
  '3':{
    name: 'Private',
    color: 'danger',
    tips: 'Group_Private_Tips',
  }
}

export const RULE_TYPE = {
  ACM: 0,
  OI: 1
}

export const CONTEST_TYPE_REVERSE = {
  '0': {
    name:'Public',
    color:'success',
    tips:'Public_Tips',
    submit:true,              // 公开赛可看可提交
    look:true,
  },
  '1':{
    name:'Private',
    color:'danger',
    tips:'Private_Tips',
    submit:false,         // 私有赛 必须要密码才能看和提交
    look:false,
  },
  '2':{
    name:'Protected',
    color:'warning',
    tips:'Protected_Tips',
    submit:false,       //保护赛，可以看但是不能提交，提交需要附带比赛密码
    look:true,
  }
}

export const CONTEST_TYPE = {
  PUBLIC: 0,
  PRIVATE: 1,
  PROTECTED: 2
}

export const USER_TYPE = {
  REGULAR_USER: 'user',
  ADMIN: 'admin',
  PROBLEM_ADMIN:'problem_admin',
  SUPER_ADMIN: 'root'
}

export const JUDGE_CASE_MODE = {
  DEFAULT: 'default',
  SUBTASK_LOWEST: 'subtask_lowest',
  SUBTASK_AVERAGE: 'subtask_average',
  ERGODIC_WITHOUT_ERROR: 'ergodic_without_error'
}

export const FOCUS_MODE_ROUTE_NAME = {
  'TrainingFullProblemDetails': 'TrainingProblemDetails',
  'ContestFullProblemDetails': 'ContestProblemDetails',
  'GroupFullProblemDetails':'GroupProblemDetails',
  'GroupTrainingFullProblemDetails': 'GroupTrainingProblemDetails'
}


export const STORAGE_KEY = {
  AUTHED: 'authed',
  PROBLEM_CODE_AND_SETTING: 'hojProblemCodeAndSetting',
  languages: 'languages',
  CONTEST_ANNOUNCE:'hojContestAnnounce',
  individualLanguageAndSetting:'hojIndividualLanguageAndSetting',
  CONTEST_RANK_CONCERNED:'hojContestRankConcerned'
}

export function buildIndividualLanguageAndSettingKey () {
  return `${STORAGE_KEY.individualLanguageAndSetting}`
}

export function buildProblemCodeAndSettingKey (problemID, contestID = null) {
  if (contestID) {
    return `${STORAGE_KEY.PROBLEM_CODE_AND_SETTING}_${contestID}_${problemID}`
  }
  return `${STORAGE_KEY.PROBLEM_CODE_AND_SETTING}_NoContest_${problemID}`
}

export function buildContestAnnounceKey (uid, contestID) {
  return `${STORAGE_KEY.CONTEST_ANNOUNCE}_${uid}_${contestID}`
}

export function buildContestRankConcernedKey(contestID) {
  return `${STORAGE_KEY.CONTEST_RANK_CONCERNED}_${contestID}`
}

