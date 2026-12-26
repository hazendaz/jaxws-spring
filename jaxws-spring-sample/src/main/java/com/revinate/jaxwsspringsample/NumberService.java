/*
 * This project is dual-licensed under the terms of the Common Development and Distribution License (CDDL) v1.0 and the GNU General Public License (GPL) v2.0 with Classpath Exception.
 *
 * You may choose either license.
 *
 * See LICENSE-CDDL-1.0 and LICENSE-GPL-2.0-CE for full license texts.
 */
package com.revinate.jaxwsspringsample;

import org.springframework.stereotype.Service;

/**
 * The Class NumberService.
 */
@Service
public class NumberService {

    /**
     * Instantiates a new number service.
     */
    public NumberService() {
    }

    /**
     * Fibonacci.
     *
     * @param index
     *            the index
     *
     * @return the int
     */
    public int fibonacci(int index) {
        if (index == 0) {
            return 0;
        }
        if (index == 1) {
            return 1;
        }
        return fibonacci(index - 1) + fibonacci(index - 2);
    }

    /**
     * Factorial.
     *
     * @param number
     *            the number
     *
     * @return the int
     */
    public int factorial(int number) {
        return number <= 1 ? 1 : number * factorial(number - 1);
    }
}
