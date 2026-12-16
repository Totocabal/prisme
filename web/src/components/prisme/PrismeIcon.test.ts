import { existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

import { PRISME_ICONS } from './PrismeIcon';

describe('PrismeIcon', () => {
    it('chaque nom a son fichier et sa règle de style', () => {
        const styles = readFileSync(resolve(__dirname, '../../styles/_prisme-icons.scss'), 'utf8');
        for (const name of PRISME_ICONS) {
            expect(existsSync(resolve(__dirname, `../../assets/prisme/icons/${name}.svg`)), name).toBe(true);
            expect(styles.includes(`'${name}'`), name).toBe(true);
        }
    });
});
