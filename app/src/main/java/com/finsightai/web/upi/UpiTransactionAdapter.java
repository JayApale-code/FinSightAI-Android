package com.finsightai.web.upi;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.finsightai.web.R;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView adapter displaying UPI transactions in pista-white Liquid Glass cards.
 */
public class UpiTransactionAdapter extends RecyclerView.Adapter<UpiTransactionAdapter.TxViewHolder> {

    public interface OnTransactionClickListener {
        void onTransactionClick(UpiTransaction transaction);
    }

    private final List<UpiTransaction> items = new ArrayList<>();
    private final OnTransactionClickListener listener;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

    public UpiTransactionAdapter(OnTransactionClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<UpiTransaction> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TxViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_upi_transaction, parent, false);
        return new TxViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TxViewHolder holder, int position) {
        UpiTransaction tx = items.get(position);
        Context context = holder.itemView.getContext();

        if (UpiPaymentApp.PHONE_PE.getPackageName().equals(tx.getPackageName())) {
            holder.ivAppLogo.setImageResource(R.drawable.ic_logo_phonepe);
        } else {
            holder.ivAppLogo.setImageResource(R.drawable.ic_logo_gpay);
        }

        holder.tvRecipient.setText(tx.getDisplayRecipient());
        holder.tvCategoryMethod.setText(tx.getCategory() + " · " + tx.getPaymentMethod());
        holder.tvAmount.setText(CurrencyFormatter.formatInr(tx.getAmountInr()));
        holder.tvDate.setText(dateFormat.format(new Date(tx.getCreatedAtMillis())));
        holder.tvRef.setText("Ref: " + tx.getBestReference());
        StatusBadgeStyler.apply(context, holder.tvStatusBadge, tx.getStatus());

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onTransactionClick(tx);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class TxViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivAppLogo;
        final TextView tvRecipient;
        final TextView tvCategoryMethod;
        final TextView tvAmount;
        final TextView tvDate;
        final TextView tvRef;
        final TextView tvStatusBadge;

        TxViewHolder(@NonNull View itemView) {
            super(itemView);
            ivAppLogo = itemView.findViewById(R.id.ivAppLogo);
            tvRecipient = itemView.findViewById(R.id.tvTxRecipient);
            tvCategoryMethod = itemView.findViewById(R.id.tvTxCategoryMethod);
            tvAmount = itemView.findViewById(R.id.tvTxAmount);
            tvDate = itemView.findViewById(R.id.tvTxDate);
            tvRef = itemView.findViewById(R.id.tvTxRef);
            tvStatusBadge = itemView.findViewById(R.id.tvTxStatusBadge);
        }
    }
}
