import { expect, it } from 'vitest'
import { momentoDe } from './tema'

it.each([
  [4, 'noche'], [5, 'manana'], [11, 'manana'], [12, 'tarde'], [16, 'tarde'],
  [17, 'atardecer'], [18, 'atardecer'], [19, 'noche'], [20, 'noche'], [0, 'noche'],
])('a las %i es %s', (hora, momento) => expect(momentoDe(hora)).toBe(momento))
