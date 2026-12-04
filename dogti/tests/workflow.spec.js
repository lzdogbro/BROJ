import { test, expect } from '@playwright/test'
import { readFileSync } from 'node:fs'
const fixturePath=process.env.DOGTI_E2E_FIXTURE
const users=fixturePath?JSON.parse(readFileSync(fixturePath,'utf8')):null
test.skip(!users,'Set DOGTI_E2E_FIXTURE to a local temporary identity fixture')

async function loginApi(request,role){const response=await request.post('/api/login',{data:users[role]});expect((await response.json()).status).toBe(200);return response.headers().authorization}
async function api(request,token,method,path,data){const response=await request.fetch('/api/ti'+path,{method,headers:{Authorization:token},data});const body=await response.json();expect(body.status,body.msg).toBe(200);return body.data}
async function loginPage(page,role){await page.goto('/login');await page.getByLabel('用户名',{exact:true}).fill(users[role].username);await page.getByLabel('密码',{exact:true}).fill(users[role].password);await page.getByRole('button',{name:'登录',exact:true}).click();await expect(page).toHaveURL(/problemset/)}

test('teacher publishes; student answers; teacher grades; student sees score and mistake',async({page,request})=>{
 const errors=[];page.on('pageerror',e=>errors.push(e.message))
 const token=await loginApi(request,'TEACHER')
 const qid=await api(request,token,'POST','/questions',{title:'浏览器测试：请解释递归',content:'请用一句话描述递归。',type:'SHORT_ANSWER',difficulty:'EASY',score:10,options:[],answer:['函数调用自身'],analysis:'递归需要终止条件。',published:true})
 await loginPage(page,'USER')
 await page.getByRole('row').filter({hasText:'浏览器测试：请解释递归'}).first().getByRole('button',{name:'开始答题'}).click()
 await expect(page.getByText('请用一句话描述递归。',{exact:true})).toBeVisible()
 await expect(page.getByText('函数调用自身',{exact:true})).toHaveCount(0)
 await page.getByPlaceholder('请输入你的答案').fill('递归就是重复执行。')
 await page.getByRole('button',{name:'交卷',exact:true}).click()
 await page.getByRole('dialog').getByRole('button',{name:'OK',exact:true}).click()
 await expect(page.getByText('等待人工批改',{exact:true})).toBeVisible()
 const attemptId=page.url().split('/').pop()
 await page.getByRole('button',{name:'退出',exact:true}).click()
 await loginPage(page,'TEACHER')
 await page.getByRole('link',{name:'阅卷中心'}).click()
 await page.getByRole('row').filter({hasText:'浏览器测试：请解释递归'}).first().getByRole('button',{name:'查看 / 阅卷'}).click()
 await page.getByRole('spinbutton').fill('4')
 await page.getByPlaceholder('评语').fill('还需要说明调用自身以及终止条件。')
 await page.getByRole('button',{name:'保存评分'}).click()
 await expect(page.getByText('得分：4 / 10',{exact:true})).toBeVisible()
 await page.screenshot({path:'/tmp/dogti-review.png',fullPage:true})
 await page.getByRole('button',{name:'退出',exact:true}).click()
 await loginPage(page,'USER')
 await page.getByRole('link',{name:'错题本'}).click()
 await expect(page.getByRole('row').filter({hasText:'浏览器测试：请解释递归'}).first()).toBeVisible()
 await page.goto('/attempts/'+attemptId)
 await expect(page.getByText('教师评语：还需要说明调用自身以及终止条件。')).toBeVisible()
 expect(errors).toEqual([])
})

test('teacher editor publishes a question and permission checks reject student writes',async({page,request})=>{
 await loginPage(page,'TEACHER')
 await page.getByRole('link',{name:'题目管理'}).click()
 await page.getByRole('button',{name:'新建题目'}).click()
 const dialog=page.getByRole('dialog')
 await dialog.getByLabel('标题',{exact:true}).fill('浏览器测试：判断题')
 await dialog.locator('.el-form-item').filter({hasText:'题型'}).locator('.el-select').click()
 await page.getByRole('option',{name:'判断题',exact:true}).click()
 await dialog.getByLabel('题干（支持多行文本与代码）').fill('0 是整数。')
 await dialog.getByText('正确',{exact:true}).click()
 await dialog.locator('.el-switch').click()
 await dialog.getByRole('button',{name:'保存题目'}).click()
 await expect(page.getByRole('row').filter({hasText:'浏览器测试：判断题'})).toBeVisible()
 const student=await loginApi(request,'USER')
 const forbidden=await request.post('/api/ti/questions',{headers:{Authorization:student},data:{}})
 expect((await forbidden.json()).status).toBe(403)
 await page.screenshot({path:'/tmp/dogti-question-bank.png',fullPage:true})
})
