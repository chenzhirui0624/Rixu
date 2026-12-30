package cn.rixu.daily

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Small arithmetic grammar shared with study tools. Never evaluates program text. */
internal class DeskMath(raw:String){
    private val s=raw.replace('×','*').replace('÷','/').replace('−','-')
        .replace('（','(').replace('）',')').replace('％','%').trim()
    private var at=0
    private val ctx=MathContext(20,RoundingMode.HALF_UP)
    private val invalid="请输入有效的加减乘除算式，可含括号和百分号"
    private fun read(ch:Char):Boolean{
        while(at<s.length&&s[at].isWhitespace())at++
        if(at==s.length||s[at]!=ch)return false
        at++
        return true
    }
    private fun term(depth:Int):BigDecimal{
        need(depth<=16,"算式嵌套太深")
        val negative=read('-')
        if(!negative)read('+')
        val v=if(read('(')){
            val x=sum(depth+1)
            need(read(')'),invalid)
            x
        }else{
            val start=at
            while(at<s.length&&(s[at] in '0'..'9'||s[at]=='.'))at++
            need(at-start in 1..22,invalid)
            s.substring(start,at).toBigDecimalOrNull()?:throw UserIssue(invalid)
        }
        val signed=if(negative)v.negate()else v
        return if(read('%'))signed.movePointLeft(2)else signed
    }
    private fun product(depth:Int):BigDecimal{
        var v=term(depth)
        while(true){
            v=when{
                read('*')->v.multiply(term(depth),ctx)
                read('/')->{val b=term(depth);need(b.signum()!=0,"除数不能为零");v.divide(b,ctx)}
                else->return v
            }
        }
    }
    private fun sum(depth:Int):BigDecimal{
        var v=product(depth)
        while(true){
            v=when{
                read('+')->v.add(product(depth),ctx)
                read('-')->v.subtract(product(depth),ctx)
                else->return v
            }
        }
    }
    fun result():String{
        need(s.length in 1..220,invalid)
        val v=sum(0)
        need(at==s.length,invalid)
        return v.readableDecimal()
    }
}
