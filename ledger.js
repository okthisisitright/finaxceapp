export const categories = {
  housing: { label: 'Housing & bills', color: '#d7f88b', icon: 'home' },
  food: { label: 'Food & groceries', color: '#75bd9a', icon: 'basket' },
  shopping: { label: 'Shopping', color: '#57927a', icon: 'bag' },
  transport: { label: 'Transport', color: '#a59ed8', icon: 'car' },
  subscriptions: { label: 'Subscriptions', color: '#e3b785', icon: 'play' },
  other: { label: 'Other', color: '#9cae9a', icon: 'dots' },
  salary: { label: 'Salary', color: '#b8ea96', icon: 'briefcase' },
  freelance: { label: 'Freelance', color: '#80c4ab', icon: 'briefcase' },
  otherIncome: { label: 'Other income', color: '#9cae9a', icon: 'arrowDownLeft' },
}

export const expenseCategories = ['housing', 'food', 'shopping', 'transport', 'subscriptions', 'other']
export const incomeCategories = ['salary', 'freelance', 'otherIncome']

export const accounts = [
  { id: 'checking', name: 'Everyday checking', icon: 'wallet', color: '#d7f88b', opening: 586523 },
  { id: 'savings', name: 'High-yield savings', icon: 'safe', color: '#75bd9a', opening: 1048320 },
  { id: 'cash', name: 'Cash wallet', icon: 'cash', color: '#a59ed8', opening: 12000 },
]

export const defaultLimits = {
  housing: 170000,
  food: 65000,
  shopping: 40000,
  transport: 26000,
  subscriptions: 12000,
  other: 15000,
}

const usd = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })
const monthName = new Intl.DateTimeFormat('en-US', { month: 'long', year: 'numeric' })
const monthDay = new Intl.DateTimeFormat('en-US', { month: 'short', day: 'numeric' })

export function money(cents) {
  return usd.format(cents / 100)
}

export function dateKey(date = new Date()) {
  return [date.getFullYear(), date.getMonth() + 1, date.getDate()]
    .map(part => String(part).padStart(2, '0')).join('-')
}

export function dateFromKey(key) {
  return new Date(key + 'T00:00:00')
}

export function shiftMonth(month, amount) {
  const base = dateFromKey(month + '-01')
  base.setMonth(base.getMonth() + amount)
  return dateKey(base).slice(0, 7)
}

export function monthLabel(month) {
  return monthName.format(dateFromKey(month + '-01'))
}

export function dayLabel(key) {
  return monthDay.format(dateFromKey(key))
}

export function daysInMonth(month) {
  const base = dateFromKey(shiftMonth(month, 1) + '-01')
  base.setDate(0)
  return base.getDate()
}

export function parseCents(value) {
  const match = /^(\d{1,7})(?:\.(\d{1,2}))?$/.exec(value.trim())
  if (!match) return null
  const cents = Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'))
  return cents > 0 ? cents : null
}

export function isDateKey(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const date = dateFromKey(value)
  return !Number.isNaN(date.getTime()) && dateKey(date) === value
}

export function monthlyTransactions(transactions, month) {
  return transactions.filter(transaction => transaction.date.startsWith(month + '-'))
}

export function sortedTransactions(transactions) {
  return [...transactions].sort((first, second) => second.date.localeCompare(first.date))
}

export function totals(transactions) {
  const result = { income: 0, expense: 0 }
  for (const transaction of transactions) result[transaction.type] += transaction.cents
  return result
}

export function expenseBreakdown(transactions) {
  const sums = Object.fromEntries(expenseCategories.map(category => [category, 0]))
  for (const transaction of transactions) {
    if (transaction.type === 'expense') sums[transaction.category] += transaction.cents
  }
  return expenseCategories
    .map(category => ({ category, cents: sums[category], ...categories[category] }))
    .sort((first, second) => second.cents - first.cents)
}

export function accountBalances(transactions, throughDate) {
  const balances = Object.fromEntries(accounts.map(account => [account.id, account.opening]))
  for (const transaction of transactions) {
    if (transaction.date > throughDate) continue
    const multiplier = transaction.type === 'income' ? 1 : -1
    balances[transaction.account] += transaction.cents * multiplier
  }
  return accounts.map(account => ({ ...account, cents: balances[account.id] }))
}

export function balanceAt(transactions, date) {
  return accountBalances(transactions, date).reduce((sum, account) => sum + account.cents, 0)
}

export function cashFlow(transactions, month, range) {
  const lastDay = daysInMonth(month)
  let intervals
  if (range === '3M') {
    intervals = [-2, -1, 0].map(offset => {
      const key = shiftMonth(month, offset)
      return {
        start: key + '-01', end: key + '-' + daysInMonth(key),
        label: monthLabel(key).split(' ')[0].slice(0, 3),
      }
    })
  } else if (range === '7D') {
    const today = dateKey()
    const end = month === today.slice(0, 7) ? Number(today.slice(-2)) : lastDay
    intervals = Array.from({ length: Math.min(end, 7) }, (_, index) => {
      const date = month + '-' + String(Math.max(1, end - 6) + index).padStart(2, '0')
      return { start: date, end: date, label: dayLabel(date) }
    })
  } else {
    intervals = [1, 8, 15, 22].map((start, index) => {
      const from = month + '-' + String(start).padStart(2, '0')
      const to = month + '-' + String(index === 3 ? lastDay : start + 6).padStart(2, '0')
      return { start: from, end: to, label: dayLabel(from) }
    })
  }

  return intervals.map(({ start, end, label }) => ({
    label,
    ...totals(transactions.filter(transaction => transaction.date >= start && transaction.date <= end)),
  }))
}

const sampleEntries = [
  [1, 'Monthly rent', 'expense', 'housing', 129500],
  [2, 'Studio North payroll', 'income', 'salary', 245000],
  [4, 'Blue Bottle Coffee', 'expense', 'food', 1650],
  [5, 'City Market', 'expense', 'food', 12756],
  [7, 'Internet & utilities', 'expense', 'housing', 14285],
  [9, 'Transit pass', 'expense', 'transport', 6750],
  [10, 'Neighborhood Market', 'expense', 'food', 8430],
  [11, 'Studio project', 'income', 'freelance', 68000],
  [13, 'Patagonia', 'expense', 'shopping', 12900],
  [15, 'Whole Foods Market', 'expense', 'food', 8694],
  [16, 'Studio North payroll', 'income', 'salary', 245000],
  [18, 'Corner Café', 'expense', 'food', 2375],
  [19, 'Bookshop', 'expense', 'shopping', 5480],
  [21, 'City Market', 'expense', 'food', 11960],
  [22, 'Spotify Premium', 'expense', 'subscriptions', 1199],
  [23, 'Lyft ride', 'expense', 'transport', 2460],
  [24, 'Freelance payout', 'income', 'freelance', 42000],
  [25, 'Neighborhood Market', 'expense', 'food', 7184],
  [26, 'Muji', 'expense', 'shopping', 5200],
  [27, 'Weekend dinner', 'expense', 'food', 6850],
]

export function sampleLedger(now = new Date()) {
  const today = dateKey(now)
  const activeMonth = today.slice(0, 7)
  const transactions = [-3, -2, -1, 0].flatMap((offset) => {
    const month = shiftMonth(activeMonth, offset)
    return sampleEntries.map(([day, name, type, category, cents], index) => {
      const account = category === 'freelance' ? 'savings' : 'checking'
      const multiplier = ['food', 'shopping', 'transport'].includes(category) ? 1 + offset * 0.07 : 1
      return {
        id: `sample-${month}-${index}`,
        date: month + '-' + String(Math.min(day, daysInMonth(month))).padStart(2, '0'),
        name, type, category, account, cents: Math.round(cents * multiplier),
      }
    })
  }).filter(transaction => transaction.date <= today)

  return { transactions, budgets: {} }
}
