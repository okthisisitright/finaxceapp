import assert from 'node:assert/strict'
import test from 'node:test'
import {
  accountBalances, cashFlow, expenseBreakdown, isDateKey, monthlyTransactions, parseCents,
  sampleLedger, shiftMonth, totals,
} from './ledger.js'

const transactions = [
  { date: '2026-01-31', type: 'income', category: 'salary', account: 'checking', cents: 100001 },
  { date: '2026-02-01', type: 'expense', category: 'food', account: 'checking', cents: 101 },
  { date: '2026-02-22', type: 'expense', category: 'food', account: 'cash', cents: 202 },
  { date: '2026-02-28', type: 'income', category: 'freelance', account: 'savings', cents: 1003 },
  { date: '2026-03-01', type: 'expense', category: 'shopping', account: 'checking', cents: 3004 },
]

test('converts decimal amounts into exact positive cents', () => {
  assert.equal(parseCents(' 0.29 '), 29)
  assert.equal(parseCents('1234.5'), 123450)
  assert.equal(parseCents('9999999.99'), 999999999)
  for (const amount of ['0', '-1.00', '1.012', '1e3', '1,000', '', '10000000']) {
    assert.equal(parseCents(amount), null)
  }
})

test('validates dates and rolls month keys across calendar years', () => {
  assert.equal(isDateKey('2024-02-29'), true)
  assert.equal(isDateKey('2026-02-29'), false)
  assert.equal(isDateKey('2026-02-31'), false)
  assert.equal(shiftMonth('2026-01', -1), '2025-12')
})

test('keeps balances and expense totals within their reporting dates', () => {
  const february = monthlyTransactions(transactions, '2026-02')
  assert.deepEqual(totals(february), { income: 1003, expense: 303 })
  assert.deepEqual(expenseBreakdown(february).slice(0, 1).map(({ category, cents }) => [category, cents]), [['food', 303]])
  const balances = accountBalances(transactions, '2026-02-28')
  assert.deepEqual(balances.map(account => account.cents - account.opening), [99900, 1003, -202])
})

test('cash-flow buckets include month-end entries exactly once', () => {
  const weekly = cashFlow(transactions, '2026-02', '1M')
  const quarterly = cashFlow(transactions, '2026-02', '3M')
  assert.deepEqual(weekly.map(point => point.expense), [101, 0, 0, 202])
  assert.deepEqual(weekly.map(point => point.income), [0, 0, 0, 1003])
  assert.deepEqual(quarterly.map(point => point.income), [0, 100001, 1003])
  assert.deepEqual(quarterly.map(point => point.expense), [0, 0, 303])
})

test('sample transactions use unique IDs and dates up to the current day', () => {
  const { transactions: sample } = sampleLedger(new Date(2026, 1, 4))
  assert.ok(sample.length > 0)
  assert.equal(new Set(sample.map(transaction => transaction.id)).size, sample.length)
  assert.ok(sample.every(transaction => isDateKey(transaction.date) && transaction.date <= '2026-02-04'))
})
