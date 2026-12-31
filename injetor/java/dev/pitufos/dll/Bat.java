package dev.pitufos.dll;

/** The picture while the mod loads: a bat before the moon and a bar up to 100%. Only rectangles, so it needs no texture, font or version. */
final class Bat {
    interface Fill { void rect(int x0, int y0, int x1, int y1, int color); }

    /** 57 ms each, on a grid of 64: x, y, length and colour of every run of pixels, one letter each from '#' on. */
    private static final String[] FRAMES = {
        "D)'$7*'$D*%$F*%#H*&$N*$$7+'$D+%$F+%#H+&$N+$$4,'$F,$$G,'#K,&$N,$#O,%$3-$$4-&#7-$$G-$$H-*#O-%$3.$$4.&#7.$$G.$$H.*#O.%$0/&$3/%#5/&$G/&$J/(#O/%$/0$$00(#50%$H0%$J0*#Q0$$-1%$/1(#41$$G1&$J1+#R1$$-2%$/2(#42$$G2&$J2+#R2$$-3%$/3(#43$$F3%$H3-#R3$$,4$$-4*#44$$H4%$J4,#S4%$V4$$*5&$-5*#45$$75$$H5%$J5,#S5%$V5$#*6&$-6*#46$$76$$H6%$J6,#S6%$V6$#*7%$,7,#57%$77$#87$$G7$$H7.#S7%$Y7%$,8$$-8.#88$$F8%$H8.#S8%$W8%$Y8%#[8%$,9$$-9-#79$$C9&$F9/#R9'$W9%$Y9%#[9%$,:$$-:-#7:$$C:&$F:/#R:'$W:%$Y:%#[:%$,;$$-;+#5;%$C;$$D;1#R;$$S;%#U;$$Y;%$*<%$,<,#5<%$8<$$?<$$D<%$F<2#U<$$Y<$#*=%$,=,#5=%$8=$$?=$$D=%$F=2#U=$$Y=$#&>&$,>$$->*#4>$$7>$$8>$#9>%$>>$$?>$#F>$$G>/#S>%$$?%$&?&#)?$$,?&$/?(#4?$$7?$$8?$#9?%$<?%$>?%#@?%$D?&$G?/#S?%$$@%$&@&#)@$$-@%$/@(#4@&$7@'#;@&$>@'#B@'$F@/#R@$$W@&$$A%$&A&#)A$$-A%$/A(#4A&$7A'#;A&$>A'#BA'$FA/#RA$$WA&$&B&$*B&#-B%$/B(#4B$$5B)#;B$$<B*#CB&$FB/#RB$$WB&#*C%#,C$$/C$$0CD#QC$$VC$$WC%#YC$$0D$$1D@#ND&$0E$$1E@#NE&$0F'$4F9#JF'$*G&$/G$#1G&$4G7#HG&$)H$$*H(#3H$$4H&#7H$%8H'#<H&%?H+#GH$$HH%#JH($OH%#QH$$)I$$*I(#3I$$4I&#7I$%8I'#<I&%?I+#GI$$HI%#JI($OI%#QI$$*J&#-J%$0J$#4J$$5J%#7J$%8J'#<J&%?J3#OJ%$4K$$5K:#LK&$5L%$7L3#GL($5M%$7M3#GM($7N%$9N-#CN($9O.$9P.$WQ%#VR&#8U$#8V$#",
        "4*$$H*%$4+$$H+%$3,$$4,$#5,%$G,$$H,%#J,$$N,&$1-%$3-$#4-$$H-%$J-$#K-$$N-$$O-%#Q-$$1.%$3.$#4.$$H.%$J.$#K.$$N.$$O.%#Q.$$-/%$0/$$1/&#4/$$H/%$J/%#L/&$O/&#R/$$-0&$00&#30$$J0$$K0'#O0%$Q0%#S0%$,1$$-1)#31$$J1$$K1'#O1%$Q1%#S1%$,2$$-2)#32$$J2$$K2'#O2%$Q2%#S2%$,3$$-3'#13%$J3$$K3'#O3%$Q3%#S3&$*4%$,4(#14%$H4&$K4-#U4$$*5%$,5(#15%$H5%$J5$#K5$$L5,#U5$$[5'#*6%$,6(#16%$H6%$J6$#K6$$L6,#U6$$[6'#)7&$,7(#17%$47&$H7%$J7/#V7$$[7%#)8&$,8*#38$$48$#58%$J8$$K8.#V8$$]8%#)9&$,9+#49$$F9%$J9$$K9.#V9$$):&$,:+#4:$$F:%$J:$$K:.#V:$$);$$*;-#4;$$F;$$G;$#H;%$J;/#V;$$$<'#)<$$*<,#3<$$7<%$?<&$G<1#U<%$$='#)=$$*=,#3=$$7=%$?=&$G=1#U=%$&>%#)>$$*>,#3>$$7>$$8>$#9>%$>>$$?>$#@>%$G>&$J>/#V>$$)?&$,?*#3?$$5?&$8?$#9?($>?'#B?%$H?&$K?.#V?$$Y?$#*@%$,@(#1@%$4@$$5@)#;@$$<@*#C@&$H@%$J@$#K@$$L@,#U@$$Y@%#*A%$,A(#1A%$4A$$5A)#;A$$<A*#CA&$HA%$JA$#KA$$LA,#UA$$YA%#*B%$,B(#1B&$4B*#;B$$<B-#FB'$JB,#SB&$*C%$,C*#3C$$4C5#FC$$GC/#SC%$,D$$-DH#RD$$,E$$-EH#RE$$,F$$-FG#QF$$-G&$0G&#3G$$4G=#NG&$,H&#/H($4H&#7H$%8H'#<H&%?H*#FH%$HH&#KH*$,I&#/I($4I&#7I$%8I'#<I&%?I*#FI%$HI&#KI*$-J%#1J'$5J%#7J$%8J'#<J&%?J,#HJ&$KJ&#NJ$$4K$$5K6#HK)$5L'$9L-#CL($5M'$9M-#CM($9N.$ZQ$#ZR$#",
        "3/%#30%#31%#N1&#32%#N2&#/3%#N3&#/4%#K5$#O5%#R5$#_5&#K6$#O6%#R6$#_6&#/7$#K7$#R7&#-8&#L8%#S8%#,9&#L9&#S9&#,:&#L:&#S:&#&;%#*;%#-;%#L;&#S;&#*<(#L<%#O<%#S<&#*=(#L=%#O=%#S=&#)>)#8>$#H>%#L>)#U>$#)?)#<?%#C?$#H?&#L?)#U?%#[?%#(@$#*@(#8@$#<@&#F@$#H@'#N@(#U@%#(A$#*A(#8A$#<A&#FA$#HA'#NA(#UA%#(B$#*B(#4B$#7B%#<B&#CB$#JB%#NB(#UB%#(C*#1C%#7C%#<C'#BC%#JC%#NC(#UC%#(D$#*D(#1D%#5D'#;D(#BD%#FD%#JD,#UD%#(E$#*E(#1E%#5E'#;E(#BE%#FE%#JE,#UE%#(F*#1F+#;F;#UF$#(G*#0G,#;G;#(H*#0H&#4H$#7H3#HH.#(I*#0I&#4I$#7I3#HI.#(J*#0J$#4J$#7J(#>J+#HJ.#(K,#7K(#>K$#@K&#DK%#HK.#(L,#3L%#7L'#BL$#HL.#(M,#3M%#7M'#BM$#HM.#)N*#3N%#8N&#BN$#HN.#)O+#8O$#DO%#GO'#LO)#)P+#8P$#DP%#GP'#LP)#*Q*#8Q$#GQ'#LQ)#,R*#LR)#-S'#3S$#LS(#-T'#3T$#LT(#/U'#4U$#KU)#0V(#KV)#1W&#KW$#NW$#1X&#KX$#NX$#",
        "R1$#R2$#13%#?7&$S7%#,8$#58)$>8$$?8$#@8%$79$$89&#;9'$?9&#B9$$7:$$8:&#;:'$?:&#B:$$);'$5;%$7;/#C;&$)<'#5<%$7<0#D<&$)='#5=%$7=0#D=&$(>$$)>'#->%$4>$$5>5#G>$$(?$$)?)#/?$$4?$$5?5#G?&$R?$$(@$$)@)#/@$$4@$$5@%#7@$%8@'#<@&%?@,#H@%$Q@$$R@&#(A$$)A)#/A$$4A$$5A%#7A$%8A'#<A&%?A,#HA%$QA$$RA&#)B$$*B&#-B%$3B$$4B&#7B$%8B'#<B&%?B.#JB$$QB$$RB&#UB$$*C&$4C$$5C0#BC$$CC*#JC%$RC$$SC%#4D$$5D0#BD$$CD+#KD&$UD%$4E$$5E0#BE$$CE+#KE&$UE%$5F%$7F/#CF$$DF+#LF%$SF%$UF%#WF%$4G$$5G&#8G$$9G-#CG$$DG-#NG&$RG$$SG)#&H&#,H&$4H$$5H'#9H.$DH.#OH%$RH*#YH%$&I&#,I&$4I$$5I'#9I.$DI.#OI%$RI*#YI%$&J%#(J$$,J&#/J$$3J$$4J*#;J$$>J%$BJ%$DJ+#LJ&$SJ%$UJ'#,K$#-K%$3K$$4K(#9K%$BK%$DK.#OK&$SK%$UK%#WK%$3L$$4L(#9L%$BL$$CL2#RL$$UL%$3M$$4M(#9M%$BM$$CM2#RM$$UM%$*N%$1N%$3N)#9N&$@N%$BN0#ON&$)O$$*O%#,O$$1O%$3O,#<O&$@O'$DO.#OO%$)P$$*P%#,P$$1P%$3P,#<P&$@P'$DP.#OP%$)Q'#-Q%$1Q%$3Q,#<Q%$CQ&$FQ,#OQ&$UQ%$(R$$)R)#0R$$1R-#;R$$DR%$FR.#QR$$SR%$UR%#WR%$(S$$)S)#0S&$3S+#;S$$DS%$FS.#QS%$SS'#(T$$)T)#0T&$3T+#;T$$DT%$FT.#QT%$ST'#)U$$*U&#-U%$3U$$4U*#;U$$FU$$GU+#OU%$RU$$SU&#VU$$*V&$3V$$4V*#;V$$FV$$GV*#NV$$QV$$SV&$/W%$3W%$5W)#;W$$FW$$GW*#NW&$QW$#RW$$/X%$3X%$5X)#;X$$FX$$GX*#NX&$QX$#RX$$/Y%#3Y%$5Y)#;Y$$GY$$HY'#LY&$OY'#-Z&$0Z$#1Z%$5Z%$7Z'#;Z$$GZ$$HZ'#LZ%$NZ'#RZ$$0[$$3[%#7[%$9[%#;[$$G[$$H[-#R[$$0\\$$3\\%#7\\%$9\\%#;\\$$G\\$$H\\-#R\\$$3]$$8]$$9]%#;]$$G]$$H]&#K]$$L]&#O]&$9^%$;^$#<^%$G^$$H^&#L^&$;_&$G_$$H_%#J_$$;`&$G`$$H`%#J`$$Ga&$Gb&$",
        "B3%$B4%$75%$?5&$B5%#D5%$76%$?6&$B6%#D6%$77$$87$#97%$>7$$?7$#@7%$B7%#D7%$78$$88&#;8'$?8&#B8%$59%$790#D9&$5:%$7:0#D:&$4;$$5;5#G;$$3<$$4<7#H<%$3=$$4=7#H=%$3>$$4>9#J>$$4?$$5?%#7?$%8?'#<?&%??.#J?$$,@&$3@$$4@&#7@$%8@'#<@&%?@/#K@$$,A&$3A$$4A&#7A$%8A'#<A&%?A/#KA$$*B%$,B&#/B$$3B$$4B:#KB'$*C%$,C&#/C$$4C$$5C8#JC$$KC&#NC&$UC%#,D&$4D&$7D.#BD$$CD,#LD%$ND&#QD$$UD%#,E&$4E&$7E.#BE$$CE,#LE%$NE&#QE$$UE%#3F%$5F%#7F%$9F,#BF%$DF-#NF&$3G$$4G(#9G($>G$#?G($DG.#OG%$1H&$4H'#8H&$>H$$?H'#CH&$FH,#OH%$1I&$4I'#8I&$>I$$?I'#CI&$FI,#OI%$1J%$3J(#8J$$?J'$DJ&$GJ-#QJ$$UJ$$VJ$#WJ%$1K%$3K(#8K$$DK&$GK.#RK$$UK'#YK%$&L%#,L&#0L$$1L*#8L&$CL$$DL0#QL%$UL$$VL&#YL%$&M%#,M&#0M$$1M*#8M&$CM$$DM0#QM%$UM$$VM&#YM%$0N$$1N+#9N%$CN$$DN0#QN%$VN&$0O$$1O-#;O$$BO$$CO2#RO$$VO$#0P$$1P-#;P$$BP$$CP2#RP$$VP$#0Q$$1Q.#CQ'$GQ.#RQ$$/R$$0R,#9R&$FR$$GR.#RR$$*S%$0S&$3S(#8S$$GS$$HS,#QS$$*T%$0T&$3T(#8T$$GT$$HT,#QT$$)U$$*U%#,U&$1U%$3U(#8U$$GU$$HU,#QU$$SU&#)V$$*V&#1V%$3V(#8V$$GV$$HV*#OV%$RV&#UV$$,W$$1W&$4W'#8W$$HW%$JW'#NW&$SW%$,X$$1X&$4X'#8X$$HX%$JX'#NX&$SX%$3Y$$4Y'#8Y$$HY%$JY'#NY$$RY$#/Z$$4Z$$5Z'#9Z%$HZ%$JZ%#LZ%$OZ&$/[%#5[&$8[$#9[%$H[%$J[%#L[%$N['#/\\%#5\\&$8\\$#9\\%$H\\%$J\\%#L\\%$N\\'#/]$$0]$#8]$$9]%#;]$$G]$$H]&#K]&$N]&#Q]$$9^&$G^$$H^%#J^$$N^&$G_&$G`&$Ga&$",
        "C2&$C3&$B4$$C4&#F4$$85$$?5&$B5(#G5$$86$$?6&$B6(#G6$$77$$87$#97%$>7$$?7$#@7%$B7(#G7$$58&$88$#98%$;8$#>8$$?8$#@8*$59%$79'#;9'$?9&#B9%$5:%$7:'#;:'$?:&#B:%$4;$$5;2#D;&$H;%$4<$$5<5#G<'$4=$$5=5#G='$3>$$4>9#J>$$3?$$4?&#7?$%8?'#<?&%??.#J?%$3@%$5@%#7@$%8@'#<@&%?@.#J@'$3A%$5A%#7A$%8A'#<A&%?A.#JA'$1B&$4B;#LB&$1C&$4C=#NC'$/D$#0D$$1D&#4D$$5D5#GD$$HD,#QD$$/E$#0E$$1E&#4E$$5E5#GE$$HE,#QE$$0F$$1F'#5F%$7F.#BF$$CF'#GF&$JF+#RF$$/G$$0G*#7G'$;G*#BG%$DG'#HG%$JG,#SG%$WG%#/H$$0H(#5H%$;H*$BH%#DH)$JH,#SH%$/I$$0I(#5I%$;I*$BI%#DI)$JI,#SI%$/J$$0J(#5J&$BJ$$CJ'#GJ&$JJ.#UJ$$-K%$/K+#7K$$DK'$HK0#UK$$-L%$/L,#8L$$GL$$HL0#UL$$-M%$/M,#8M$$GM$$HM0#UM$$-N%$/N,#8N$$GN$$HN0#UN$$'O%#-O%$/O,#8O$$FO$$GO1#UO$$WO'#'P%#-P%$/P,#8P$$FP$$GP1#UP$$WP'#-Q&$0Q(#5Q%$7Q%#9Q%$DQ%$FQ%#HQ%$JQ,#SQ%$WQ'#/R$$0R(#5R)$FR%$JR$$KR+#SR%$/S$$0S(#5S%$JS$$KS+#SS%$WS%#/T$$0T(#5T%$JT$$KT+#ST%$WT%#/U%$1U'#5U%$JU%$LU(#QU$$RU$#SU%$0V$$1V'#5V%$KV$$LV(#QV%$,W&#1W%$3W'#7W$$KW$$LW&#OW%$,X&#1X%$3X'#7X$$KX$$LX&#OX%$,Y&#3Y$$4Y&#7Y$$KY$$LY&#OY%$4Z&$7Z$#8Z$$JZ$$KZ&#NZ$$7[%$H[%$J[%#L[%$7\\%$H\\%$J\\%#L\\%$J]%$N]&#;^$#N^$#;_$#N_$#",
        "41&#F1$$42&#F2$$33(#D3%$F3%#H3%$L3&#14'#74$#?4$#D4'#H4%$L4(#05'#55%#>5$#C5$$D5%#F5%$N5'#06'#56%#>6$#C6$$D6%#F6%$N6'#/7)#O7'#/8(#;8$#J8'#O8'#-9*#;9$#G9$#J9'#O9)#-:*#;:$#G:$#J:'#O:)#,;$#/;'#5;&#;;&#D;%#K;-#,<+#5<&#9<(#D<%#K<-#,=+#5=&#9=(#D=%#K=-#,>$#/>(#9>)#@>%#C>&#G>$#K>+#U>$#*?*#3?$#7?$#9?)#@?+#K?+#U?$#*@*#3@%#7@$#9@4#K@+#U@$#*A*#3A%#7A$#9A4#KA+#UA$#*B*#3B,#>B;#*C*#4C+#>C8#UC$#*D%#-D'#4D$#8D'#>D(#DD&#HD&#LD-#WD%#*E%#-E'#4E$#8E'#>E(#DE&#HE&#LE-#WE%#*F*#4F$#9F&#?F'#DF&#LF&#QF(#WF%#*G%#-G'#7G$#9G&#?G&#FG$#LG&#QG(#WG%#*H%#-H'#;H$#?H&#HH%#KH'#QH(#WH%#*I%#-I'#;I$#?I&#HI%#KI'#QI(#WI%#,J(#?J$#FJ$#KJ&#OJ)#WJ%#,K(#;K$#KK$#OK)#WK%#-L'#OL%#RL$#VL&#-M'#OM%#RM$#VM&#-N%#0N$#ON&#VN$#/O%#OO&#VO$#/P%#OP&#VP$#0Q&#OQ%#ZQ%#1R%#NR$#UR$#NS$#RS$#NT$#RT$#1U&#3V$#QV%#QW%#QX%#/Y$#5Z%#Q[$#Q\\$#Q^$#Q_$#"
    };
    private static final int[] COLORS = {0x202020, 0x54556B, 0xFFFFFF};
    /** 0 to 9 and %, 3 x 5 pixels. */
    private static final int[] DIGITS = {0x7B6F, 0x2C97, 0x73E7, 0x73CF, 0x5BC9, 0x79CF, 0x79EF, 0x7249, 0x7BEF, 0x7BCF, 0x52A5};
    private static final int BACK = 0x3B3060, MOON = 0xE8E2F8, BAR = 0xFFFFFF;

    /** What is done for sure, and how far the bar may creep until the next step. */
    private static volatile float done, limit;
    private static float shown;
    private static long last;

    static void step(float done, float limit) {
        Bat.done = done;
        Bat.limit = limit;
    }

    static boolean full() { return shown >= 1; }

    static void draw(Fill out, int width, int height, float alpha) {
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - last) / 1e9f), to = done;
        last = now;
        shown = shown < to ? Math.min(to, shown + Math.max((to - shown) * 8, 0.3f) * seconds) : shown + Math.max(0, limit - shown) * 0.5f * seconds;

        int a = Math.round(alpha * 255) << 24, unit = Math.max(1, height / 110), x = width / 2, y = height * 2 / 5;
        out.rect(0, 0, width, height, a | BACK);
        for (int row = -31; row < 31; row++) {
            int half = (int) Math.round(Math.sqrt(31 * 31 - (row + 0.5) * (row + 0.5)));
            out.rect(x - half * unit, y + row * unit, x + half * unit, y + (row + 1) * unit, a | MOON);
        }
        String frame = FRAMES[(int) (now / 57_000_000 % FRAMES.length)];
        int left = x - 29 * unit, top = y - 34 * unit;
        for (int i = 0; i < frame.length(); i += 4) {
            int px = left + (frame.charAt(i) - '#') * unit, py = top + (frame.charAt(i + 1) - '#') * unit;
            out.rect(px, py, px + (frame.charAt(i + 2) - '#') * unit, py + unit, a | COLORS[frame.charAt(i + 3) - '#']);
        }

        int half = 45 * unit, bar = y + 40 * unit, thick = 4 * unit;
        out.rect(x - half - unit, bar - unit, x + half + unit, bar, a | BAR);
        out.rect(x - half - unit, bar + thick, x + half + unit, bar + thick + unit, a | BAR);
        out.rect(x - half - unit, bar, x - half, bar + thick, a | BAR);
        out.rect(x + half, bar, x + half + unit, bar + thick, a | BAR);
        out.rect(x - half, bar, x - half + Math.round(2 * half * shown), bar + thick, a | BAR);
        int percent = (int) (shown * 100), count = percent > 99 ? 4 : percent > 9 ? 3 : 2, at = x - (count * 4 - 1) * unit / 2;
        for (int i = count - 1, rest = percent; i >= 0; i--) {
            int bits = DIGITS[i == count - 1 ? 10 : rest % 10];
            if (i < count - 1) rest /= 10;
            for (int p = 0; p < 15; p++) if ((bits >> 14 - p & 1) != 0) {
                int px = at + (i * 4 + p % 3) * unit, py = bar + thick + (4 + p / 3) * unit;
                out.rect(px, py, px + unit, py + unit, a | BAR);
            }
        }
    }

    private Bat() {}
}
